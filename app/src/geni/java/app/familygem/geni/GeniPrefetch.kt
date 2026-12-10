package app.familygem.geni

import android.content.Context
import android.net.ConnectivityManager
import app.familygem.geni.sync.AlbumLoader
import app.familygem.geni.sync.DownloadKind
import app.familygem.geni.sync.DownloadProgress
import app.familygem.geni.sync.LoadPolicy
import app.familygem.geni.sync.LoadResult
import app.familygem.geni.sync.SyncStore
import app.familygem.geni.sync.Prefetcher
import app.familygem.geni.sync.RelativesIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Loads Geni relatives in background, up to a number of relationship steps from a person.
 * Runs in the app process, not in WorkManager: upstream Notifier calls WorkManager.cancelAllWork() on every tree save,
 * which would cancel the work after its first load.
 */
object GeniPrefetch {

    private const val TAG = "GeniPrefetch"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutexes = mutableMapOf<Int, Mutex>()
    /** Trees with a daily refresh queued or running. */
    private val dailyRunning = mutableSetOf<Int>()
    /** Trees of [dailyRunning] for which another trigger arrived: checked again once their pass ends. */
    private val dailyMissed = mutableSetOf<Int>()
    private const val PREFS = "geni_refresh"
    private const val CHECK_MILLIS = 3600 * 1000L
    private var timer: kotlinx.coroutines.Job? = null

    /** Checks the daily refresh every hour while the app process lives, so an app kept open for days on one Wi-Fi refreshes too. */
    @Synchronized
    fun startTimer(context: Context) {
        if (timer?.isActive == true) return
        val app = context.applicationContext
        timer = scope.launch {
            while (true) {
                kotlinx.coroutines.delay(CHECK_MILLIS)
                dailyRefresh(app)
            }
        }
    }

    /** Forgets the daily refresh time of a deleted tree, so a new tree with the same ID gets its first pass. */
    fun forget(context: Context, treeId: Int) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("tree$treeId").remove("tree${treeId}_scope").apply()
    }

    /**
     * Queues a prefetch after any other prefetch of the same tree.
     * @param kind How the sync backlog names it: the first pass after the tree was made, or "Keep offline"
     */
    fun enqueue(context: Context, treeId: Int, startGeniId: String, depth: Int, includePhotos: Boolean = false, kind: DownloadKind = DownloadKind.PREFETCH) {
        queue(context.applicationContext, treeId, kind, startGeniId) { app, progress ->
            run(app, treeId, startGeniId, depth, unmeteredOnly = false, includePhotos = includePhotos, progress = progress)
        }
    }

    /** Runs [block] after the other passes of the tree; listed in the backlog as queued until it holds the tree's mutex. */
    private fun queue(app: Context, treeId: Int, kind: DownloadKind, geniId: String?, block: suspend (Context, DownloadProgress) -> Unit) {
        val mutex = synchronized(mutexes) { mutexes.getOrPut(treeId) { Mutex() } }
        scope.launch {
            val waiting = Geni.downloads.queue(treeId, kind, geniId)
            try {
                mutex.withLock { waiting.run { block(app, it) } }
            } finally {
                waiting.remove() // Also when cancelled while waiting for the mutex
            }
        }
    }

    /** @return False if the pass stopped before visiting everyone */
    private suspend fun run(
        context: Context, treeId: Int, start: String, depth: Int, unmeteredOnly: Boolean, includePhotos: Boolean = false, progress: DownloadProgress
    ): Boolean {
        if (!withContext(Dispatchers.Main) { AppTreeHost.treeExists(treeId) }) return true
        val store = Geni.store(context)
        val loader = Geni.loader(context)
        val album = if (includePhotos) Geni.albumLoader(context) else null
        val began = System.currentTimeMillis()
        val prefetcher = Prefetcher(
            loader = { id ->
                loader.load(treeId, id).also { result ->
                    if (album != null && result is LoadResult.Loaded) downloadAlbum(album, store, treeId, result.profileId ?: id)
                    if (result is LoadResult.Loaded) progress.step() // People loaded; the total of a branch pass is not known
                }
            },
            relatives = { RelativesIndex.relatives(store.unionLinks(treeId), it) },
            isFresh = { id ->
                val fresh = store.link(treeId, id)?.let { !LoadPolicy.shouldLoad(it, System.currentTimeMillis()) } ?: false
                // A person loaded earlier is skipped, but its photos may still be missing
                if (fresh && album != null) downloadAlbum(album, store, treeId, id)
                fresh
            },
            mayLoad = { !unmeteredOnly || (!metered(context) && GeniSettings.dailyRefresh(context)) } // The background pass also stops when switched off
        )
        val loads = prefetcher.run(start, depth)
        Timber.tag(TAG).i("Tree $treeId: $loads loads from $start, depth $depth, in ${System.currentTimeMillis() - began} ms" +
                if (prefetcher.completed) "" else ", stopped")
        return prefetcher.completed
    }

    /** Photos are a bonus: a failure here never stops the prefetch. */
    private suspend fun downloadAlbum(album: AlbumLoader, store: SyncStore, treeId: Int, geniId: String) {
        try {
            val gedcomId = store.link(treeId, geniId)?.gedcomId ?: return
            album.downloadAll(treeId, geniId, gedcomId) { photo, e -> Timber.tag(TAG).w(e, "Photo ${photo.id} of $geniId not downloaded") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Album of $geniId not downloaded")
        }
    }

    private fun metered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        // No network blocks it; a metered one only while the user keeps the background refresh to Wi-Fi
        return manager?.activeNetwork == null || (manager.isActiveNetworkMetered && !GeniSettings.syncOnMobile(context))
    }

    /**
     * Refreshes the radius of every Geni tree around its root, once a day, on an unmetered network unless the user allowed mobile data:
     * people loaded more than a day ago are loaded again, so changes made by others on Geni reach the cache.
     */
    fun dailyRefresh(context: Context) {
        val app = context.applicationContext
        if (!GeniSettings.dailyRefresh(app)) return // Switched off on the Account screen
        scope.launch {
            try {
                val metered = metered(app)
                val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                for (tree in Geni.store(app).trees()) {
                    if (!withContext(Dispatchers.Main) { AppTreeHost.treeExists(tree.treeId) }) continue
                    val key = "tree${tree.treeId}"
                    val scopeKey = "tree${tree.treeId}_scope"
                    // Reserved in memory before queueing, so a second trigger (app start and network) does not queue it again;
                    // the time is saved only after a complete pass, so a pass cut short (app closed, login needed,
                    // metered network, failed loads) is due again at the next trigger
                    // A trigger during a pass is not lost: the tree is checked again when the pass ends
                    val last = LoadPolicy.dailyRefreshLast(prefs.getLong(key, -1).takeIf { it >= 0 }, prefs.getString(scopeKey, null), tree)
                    val admitted = synchronized(dailyRunning) {
                        if (tree.treeId in dailyRunning) dailyMissed.add(tree.treeId)
                        tree.treeId !in dailyRunning && LoadPolicy.dailyRefreshDue(last, now, metered) && dailyRunning.add(tree.treeId)
                    }
                    if (!admitted) continue
                    Timber.tag(TAG).i("Daily refresh of tree ${tree.treeId}")
                    queue(app, tree.treeId, DownloadKind.DAILY_REFRESH, tree.rootGeniId) { context, progress ->
                        try {
                            if (!GeniSettings.dailyRefresh(context)) return@queue // Switched off while it waited in the queue
                            val info = Geni.store(context).tree(tree.treeId) ?: return@queue // The root may have moved meanwhile
                            val completed = run(context, info.treeId, info.rootGeniId, info.prefetchDepth, unmeteredOnly = true, progress = progress)
                            // Saved only for the root and depth the pass covered, and not for a tree deleted meanwhile
                            val covered = LoadPolicy.dailyRefreshScope(info)
                            if (completed && Geni.store(context).tree(info.treeId)?.let(LoadPolicy::dailyRefreshScope) == covered) {
                                prefs.edit().putLong(key, System.currentTimeMillis()).putString(scopeKey, covered).apply()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.tag(TAG).e(e, "Daily refresh of tree ${tree.treeId} failed")
                        } finally {
                            val again = synchronized(dailyRunning) { dailyRunning.remove(tree.treeId); dailyMissed.remove(tree.treeId) }
                            if (again) dailyRefresh(context)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Daily refresh failed")
            }
        }
    }
}
