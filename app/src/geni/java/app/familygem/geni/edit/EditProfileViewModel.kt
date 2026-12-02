package app.familygem.geni.edit

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.google.gson.Gson

/**
 * What the Edit profile screen shows: the profile [draft], and the child editor open over it, a language ([locale]) or a life
 * event ([event]). A child edits its own copy: Done applies it to the draft, Back drops it.
 */
data class EditState(
    val draft: ProfileDraft,
    /** The language being edited and the code it had when opened (null: a language being added). */
    val locale: LocaleDraft? = null,
    val localeOriginal: String? = null,
    /** The language list is open to choose a language for [locale] or a new one. */
    val pickingLocale: Boolean = false,
    val event: EventDraft? = null,
    val eventErrors: Set<EventError> = emptySet(),
    /** The errors found by the last Save. */
    val errors: List<ProfileError> = emptyList()
)

/**
 * Holds the Edit profile form across configuration changes, and as JSON in the saved state across a process restart.
 * Nothing here touches the tree: [EditProfileHost] applies the draft on Save.
 */
class EditProfileViewModel(private val handle: SavedStateHandle) : ViewModel() {

    var state by mutableStateOf<EditState?>(restore())

    /** A save is running: further taps on Save are ignored. */
    var saving = false

    init {
        // The errors of the last Save are not kept: they are found again by the next Save (and their sealed type does not survive JSON)
        handle.setSavedStateProvider(KEY) { Bundle().apply { state?.let { putString(KEY, gson.toJson(it.copy(errors = emptyList()))) } } }
    }

    private fun restore(): EditState? = handle.get<Bundle>(KEY)?.getString(KEY)?.let {
        runCatching { gson.fromJson(it, EditState::class.java) }.getOrNull()
    }

    fun update(change: (EditState) -> EditState) {
        state = state?.let(change)
    }

    fun updateDraft(change: (ProfileDraft) -> ProfileDraft) = update { it.copy(draft = change(it.draft), errors = emptyList()) }

    /** Opens the language [code] of the draft; null opens a new language (the language list first). */
    fun openLocale(code: String?) = update { s ->
        if (code == null) s.copy(pickingLocale = true, locale = null, localeOriginal = null)
        else s.copy(locale = s.draft.locales.firstOrNull { it.code == code } ?: LocaleDraft(code), localeOriginal = code, event = null)
    }

    /** The language chosen in the list: for the language being edited, or a new one. */
    fun chooseLocale(code: String) = update { s ->
        val current = s.locale
        if (current != null) s.copy(locale = current.copy(code = code), pickingLocale = false)
        else s.copy(locale = LocaleDraft(code), localeOriginal = null, pickingLocale = false, event = null)
    }

    /** Done in the language editor: the language goes into the draft (in place of the one opened). */
    fun applyLocale() = update { s ->
        val locale = s.locale ?: return@update s
        val list = s.draft.locales.toMutableList()
        // The list never offers a language already listed, so the code is not taken by another row
        val index = list.indexOfFirst { it.code == s.localeOriginal }
        if (index >= 0) list[index] = locale else list += locale
        s.copy(draft = s.draft.copy(locales = list), locale = null, localeOriginal = null)
    }

    /** Remove in the language editor: the language leaves the draft. */
    fun removeLocale() = update { s ->
        s.copy(draft = s.draft.copy(locales = s.draft.locales.filter { it.code != s.localeOriginal }), locale = null, localeOriginal = null)
    }

    /**
     * Changes the event [tag] where the user sees it: in the event editor while that event is open (beside the form on a wide window, so
     * the cause of death typed in the form and the editor's copy cannot overwrite each other), else in the draft.
     */
    fun editEvent(tag: String, change: (EventDraft) -> EventDraft) = update { s ->
        if (s.event?.tag == tag) s.copy(event = change(s.event))
        else s.copy(draft = s.draft.withEvent(change(s.draft.event(tag))), errors = emptyList())
    }

    /** The event [tag] as the user sees it: the open editor's copy, else the draft's. */
    fun shownEvent(tag: String): EventDraft? = state?.let { s -> s.event?.takeIf { it.tag == tag } ?: s.draft.event(tag) }

    fun openEvent(tag: String) = update { it.copy(event = it.draft.event(tag), eventErrors = emptySet(), locale = null) }

    /** Done in the event editor, after [errors] were checked: the event goes into the draft, or the editor stays with its errors. */
    fun applyEvent(errors: Set<EventError>): Boolean {
        val s = state ?: return false
        val event = s.event ?: return true
        if (errors.isNotEmpty()) {
            state = s.copy(eventErrors = errors)
            return false
        }
        state = s.copy(draft = s.draft.withEvent(event), event = null, eventErrors = emptySet(), errors = emptyList())
        return true
    }

    /** Back in a child editor: its pending changes go. */
    fun closeChild() = update { it.copy(locale = null, localeOriginal = null, pickingLocale = false, event = null, eventErrors = emptySet()) }

    companion object {
        private const val KEY = "app.familygem.geni.editProfile"
        private val gson = Gson()
    }
}
