package app.familygem.geni.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.familygem.geni.Geni
import app.familygem.geni.api.GeniAuthRequiredException
import app.familygem.geni.api.GeniProfile
import app.familygem.geni.auth.AuthResult
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.auth.TokenStore
import app.familygem.geni.sync.AccountMismatchException
import app.familygem.geni.sync.TreeOwnership
import app.familygem.geni.ui.LoginState.Kind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

data class AccountProfile(val id: String, val name: String)

/** What the login screen needs from Geni and from the app; a fake in tests. */
interface LoginFlow {
    /** The account of the stored login, or, with [candidate], of that login, which is not stored yet and stays unstored. */
    suspend fun profile(candidate: AuthResult.Success? = null): AccountProfile

    /** The tree on this device compared with this account. */
    suspend fun ownership(profileId: String): TreeOwnership

    /** False when no tree host is installed. */
    val canCreateTrees: Boolean

    /** Creates the tree of the signed-in account, or finishes an interrupted setup of it, and returns its ID. */
    suspend fun createTree(): Int

    /** Stores [candidate] as the login and lets the queued uploads run. Called only after its account was found to be allowed. */
    fun accept(candidate: AuthResult.Success)
}

sealed interface LoginState {
    object Idle : LoginState
    object LoadingProfile : LoginState
    /** [canCreate]: the account's tree is missing or its setup unfinished, and a tree host is there to set it up. */
    data class Account(val name: String, val canCreate: Boolean) : LoginState
    data class Creating(val name: String) : LoginState

    /** A tree waits to be shown; stays here until a screen claims it and manages to open it. */
    data class ReadyToOpen(val name: String, val treeId: Int, val created: Boolean) : LoginState

    /** Claimed by a screen that is opening it now. */
    data class Opening(val name: String, val treeId: Int, val created: Boolean) : LoginState

    /** The tree is on screen. Every login screen of this operation, also a replacement made by rotation, should close. */
    object Opened : LoginState

    /**
     * [name] and [canCreate] are known when the profile was loaded; [canCreate] offers Try again, which runs the tree setup.
     * [sessionEnded]: an [Kind.AUTH_REQUIRED] of the stored login (expired or refused), not of a login being made.
     */
    data class Failed(val kind: Kind, val message: String?, val name: String?, val canCreate: Boolean, val sessionEnded: Boolean = false) : LoginState

    enum class Kind { OFFLINE, AUTH_REQUIRED, OPEN_FAILED, ACCOUNT_MISMATCH, OTHER }
}

/**
 * The work between a Geni login and the tree on screen. It lives as long as the login screen,
 * so rotation neither loses the result nor starts the work twice. It never touches views or activities.
 * Every start (or [reset]) makes older work obsolete: its result is dropped.
 */
class GeniLoginViewModel(private val flow: LoginFlow, scope: CoroutineScope? = null) : ViewModel() {

    private val work: CoroutineScope = scope ?: viewModelScope
    private val _state = MutableStateFlow<LoginState>(LoginState.Idle)
    val state: StateFlow<LoginState> = _state
    private var generation = 0
    private var job: Job? = null
    private var profile: AccountProfile? = null
    private val createLock = Mutex()

    /**
     * Saved login: shows the account and never opens a complete tree. With [setup] (the Sign in screen) a missing tree is imported, or an
     * interrupted import finished, at once and then opened, as after a fresh login; without it (the Account tab) [LoginState.Account]
     * says so with `canCreate`, and the page sends the user to the Sign in screen.
     */
    fun openAccount(setup: Boolean = false) = start(null) { mine, p, _ ->
        when (val own = flow.ownership(p.id)) {
            TreeOwnership.Other -> mismatch(mine, p)
            else -> {
                val needed = flow.canCreateTrees && !(own is TreeOwnership.Own && own.complete)
                if (needed && setup) create(mine, p) else publish(mine, LoginState.Account(p.name, needed))
            }
        }
    }

    /**
     * Fresh login: opens the tree of the account, creating it first if there is none.
     * The login is stored only when its account may use this device's tree; for another account nothing is stored and
     * nothing runs under it, so queued edits cannot go out as the wrong user.
     */
    fun completeLogin(candidate: AuthResult.Success) = completeLogin { candidate }

    /** [completeLogin] for a login that must be fetched first ([login]: the exchange of an authorization code); it fails as the rest does. */
    fun completeLogin(login: suspend () -> AuthResult.Success) = start(login) { mine, p, candidate ->
        // Under the creation lock: a creation that is still registering its tree (it cannot be cancelled) must finish first,
        // or this login would be stored for an account that the tree it is about to register refuses
        val own = createLock.withLock {
            val own = flow.ownership(p.id)
            if (own == TreeOwnership.Other) return@start mismatch(mine, p)
            if (mine != generation) return@start // Dropped (logout, newer login): its login must not be stored
            flow.accept(candidate!!)
            own
        }
        when {
            own is TreeOwnership.Own && own.complete -> publish(mine, LoginState.ReadyToOpen(p.name, own.treeId, created = false))
            flow.canCreateTrees -> create(mine, p)
            else -> publish(mine, LoginState.Account(p.name, canCreate = false))
        }
    }

    /** True while a screen with no stored login must keep showing this state (a login being checked, or its failure) instead of the logged-out view. */
    fun holdsState(): Boolean = _state.value.let { it is LoginState.LoadingProfile || it is LoginState.Failed }

    /** The Try again button after a failed setup: runs it again. A tree registered by an attempt that failed later is reused. */
    fun createTree() {
        val p = profile ?: return
        val s = _state.value
        if (!((s is LoginState.Account && s.canCreate) || (s is LoginState.Failed && s.canCreate))) return // Already running or done
        job?.cancel()
        val mine = ++generation
        publish(mine, LoginState.Creating(p.name))
        job = work.launch {
            guarded(mine) { create(mine, p) }
        }
    }

    /** True for the one screen that may now open the tree. */
    fun claim(treeId: Int): Boolean {
        while (true) {
            val s = _state.value
            if (s !is LoginState.ReadyToOpen || s.treeId != treeId) return false
            if (_state.compareAndSet(s, LoginState.Opening(s.name, s.treeId, s.created))) return true
        }
    }

    /** The screen was cancelled before the tree was shown: the next screen can claim it again. */
    fun release(treeId: Int) {
        val s = _state.value
        if (s is LoginState.Opening && s.treeId == treeId) _state.compareAndSet(s, LoginState.ReadyToOpen(s.name, s.treeId, s.created))
    }

    /** The tree is on screen: the claim is used up. */
    /** @return false if the claim no longer holds (logout or a newer login came meanwhile). */
    fun opened(treeId: Int): Boolean = settle(treeId) { LoginState.Opened }

    /** The tree could not be read: no automatic retry. */
    fun openFailed(treeId: Int): Boolean = settle(treeId) { LoginState.Failed(Kind.OPEN_FAILED, null, it, canCreate = false) }

    /** Logout: whatever is running or waiting is dropped. */
    fun reset() {
        generation++
        job?.cancel()
        job = null
        profile = null
        _state.value = LoginState.Idle
    }

    private fun settle(treeId: Int, next: (String) -> LoginState): Boolean {
        val s = _state.value
        return s is LoginState.Opening && s.treeId == treeId && _state.compareAndSet(s, next(s.name))
    }

    private fun mismatch(mine: Int, p: AccountProfile) = publish(mine, LoginState.Failed(Kind.ACCOUNT_MISMATCH, null, p.name, canCreate = false))

    private fun start(login: (suspend () -> AuthResult.Success)?, block: suspend (mine: Int, p: AccountProfile, candidate: AuthResult.Success?) -> Unit) {
        job?.cancel()
        val mine = ++generation
        profile = null
        publish(mine, LoginState.LoadingProfile)
        job = work.launch {
            guarded(mine, newLogin = login != null) {
                val candidate = login?.invoke()
                val p = flow.profile(candidate)
                if (mine == generation) profile = p
                block(mine, p, candidate)
            }
        }
    }

    private suspend fun create(mine: Int, p: AccountProfile) {
        publish(mine, LoginState.Creating(p.name))
        // One creation at a time. Waiting for the lock can be cancelled (logout, newer login), so a dropped login never creates.
        // Once the lock is held the work is not cancellable: leaving the screen must not leave a half-made tree.
        // The tree is looked up again inside the lock: a newer login must reuse the tree an older, still writing creation registers.
        val made = createLock.withLock {
            withContext(NonCancellable) {
                when (val own = flow.ownership(p.id)) {
                    is TreeOwnership.Own -> if (own.complete) own.treeId to false else flow.createTree() to true // An interrupted setup is finished
                    TreeOwnership.Other -> null
                    TreeOwnership.None -> flow.createTree() to true
                }
            }
        }
        if (made == null) mismatch(mine, p) else publish(mine, LoginState.ReadyToOpen(p.name, made.first, made.second))
    }

    private suspend fun guarded(mine: Int, newLogin: Boolean = false, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val p = profile
            val canCreate = p != null && flow.canCreateTrees
            val failed = when (e) {
                is GeniAuthRequiredException -> LoginState.Failed(Kind.AUTH_REQUIRED, null, p?.name, canCreate = false, sessionEnded = !newLogin)
                is AccountMismatchException -> LoginState.Failed(Kind.ACCOUNT_MISMATCH, null, p?.name, canCreate = false)
                is IOException -> LoginState.Failed(Kind.OFFLINE, null, p?.name, canCreate)
                else -> LoginState.Failed(Kind.OTHER, e.localizedMessage, p?.name, canCreate)
            }
            publish(mine, failed)
        }
    }

    private fun publish(mine: Int, next: LoginState) {
        if (mine == generation) _state.value = next
    }
}

class GeniLoginViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = GeniLoginViewModel(AppLoginFlow(context.applicationContext)) as T
}

/** The name the account screen shows: Geni's display name, else first and last name, else the profile ID (never blank). */
internal fun accountName(p: GeniProfile): String =
    p.name?.takeIf { it.isNotBlank() } ?: listOfNotNull(p.firstName, p.lastName).joinToString(" ").trim().ifEmpty { p.id }

/** The real thing: Geni client, loader and tree host. */
class AppLoginFlow(private val context: Context, private val tokens: TokenStore = EncryptedTokenStore(context)) : LoginFlow {
    override suspend fun profile(candidate: AuthResult.Success?): AccountProfile {
        val client = Geni.client(context)
        val p = if (candidate == null) client.currentProfile() else client.profileForLogin(candidate)
        return AccountProfile(p.id, accountName(p))
    }

    override suspend fun ownership(profileId: String): TreeOwnership =
        if (Geni.host != null) Geni.loader(context).ownership(profileId) else TreeOwnership.None

    override val canCreateTrees: Boolean get() = Geni.host != null

    override suspend fun createTree(): Int = Geni.loader(context).ensureTree()

    override fun accept(candidate: AuthResult.Success) {
        tokens.save(candidate)
        Geni.resumeUploads?.invoke() // Uploads stopped for the missing login
    }
}
