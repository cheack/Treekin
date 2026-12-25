package app.familygem.geni

import android.content.Context
import app.familygem.geni.api.GeniClient
import app.familygem.geni.api.RateLimiter
import app.familygem.geni.auth.EncryptedTokenStore
import app.familygem.geni.report.ErrorReports
import app.familygem.geni.sync.AlbumLoader
import app.familygem.geni.sync.ConflictResolver
import app.familygem.geni.sync.DownloadFeed
import app.familygem.geni.sync.GeniLoader
import app.familygem.geni.sync.LargePhotos
import app.familygem.geni.sync.Outcome
import app.familygem.geni.sync.logKey
import app.familygem.geni.sync.PhotoDeletionGuard
import app.familygem.geni.sync.PhotoScaler
import app.familygem.geni.sync.DocumentLoader
import app.familygem.geni.sync.DocumentSync
import app.familygem.geni.sync.VideoLoader
import app.familygem.geni.sync.VideoSync
import app.familygem.geni.sync.PhotoSync
import app.familygem.geni.sync.RoomSyncStore
import app.familygem.geni.sync.SyncQueue
import app.familygem.geni.sync.SyncStore
import app.familygem.geni.sync.Uploader
import app.familygem.geni.sync.UploadWaits
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import timber.log.Timber

/** Entry point of the Geni.com integration, called from upstream code through GENI-HOOK lines. */
object Geni {

    val config: GeniConfig by lazy { GeniConfig.fromBuildConfig() }

    /** True when the build has a Geni app ID (from geni.properties). */
    val isConfigured: Boolean
        get() = config.isConfigured

    /** One limiter for the whole app, because Geni counts all requests of the user together. */
    private val limiter by lazy { RateLimiter { System.currentTimeMillis() } }

    /** Photos Geni confirmed deleted, shared by the uploader and both loaders for the life of the process. */
    private var photoGuard: PhotoDeletionGuard? = null

    @Synchronized
    private fun photoGuard(context: Context): PhotoDeletionGuard = photoGuard ?: PhotoDeletionGuard(store(context)).also { photoGuard = it }

    /** Downloads running or queued now, for the sync backlog. */
    val downloads = DownloadFeed()

    /** Trees whose uploads stopped (back-off or login), set by the app's upload runner, for the sync backlog. */
    val uploadWaits = UploadWaits()

    @Volatile
    private var client: GeniClient? = null
    private var store: SyncStore? = null

    /** Starts the uploads of every tree with pending changes; set by the app glue, called after login and "Retry all". */
    @Volatile
    var resumeUploads: (() -> Unit)? = null

    /** Access to FamilyGem trees, set by the app glue. */
    @Volatile
    var host: TreeHost? = null

    /** One client for the process, also when threads ask at once (each would bring its own connection pool). */
    fun client(context: Context): GeniClient = client ?: synchronized(this) {
        client ?: GeniClient(
            baseUrl = "https://${config.host}/api/".toHttpUrl(),
            tokens = EncryptedTokenStore(context.applicationContext),
            limiter = limiter,
            http = GeniClient.defaultHttp().addInterceptor(app.familygem.geni.log.ApiLogInterceptor()).build(),
            refresher = tokenEndpoint()
        ).also { client = it }
    }

    /** Geni's token endpoint: exchanges the code of a login, and renews a login from its refresh token. */
    fun tokenEndpoint(): app.familygem.geni.auth.TokenEndpoint =
        app.familygem.geni.auth.TokenEndpoint("https://${config.host}/".toHttpUrl(), config.appId, config.redirectUri,
            http = GeniClient.defaultHttp().addInterceptor(app.familygem.geni.log.ApiLogInterceptor()).build())

    /** IDs of deleted trees whose Geni rows are still being removed: a new tree must not take one, or the cleanup would wipe it. */
    private val cleaning = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()

    fun isCleaning(treeId: Int) = treeId in cleaning

    /** Forgets the Geni data of a deleted tree in [scope]. The ID stays taken until the rows are gone. */
    fun forgetTree(context: Context, treeId: Int, scope: kotlinx.coroutines.CoroutineScope) {
        GeniTrees.remove(treeId)
        downloads.forget(treeId)
        forgetLargePhotos(context)
        cleaning.add(treeId)
        scope.launch { try { store(context).deleteTree(treeId) } finally { cleaning.remove(treeId) } }
    }

    @Synchronized
    fun store(context: Context): SyncStore = store ?: RoomSyncStore(context.applicationContext).also { store = it }

    private var queue: SyncQueue? = null

    /** The upload queue; one instance, so its per-tree locks are shared. */
    @Synchronized
    fun queue(context: Context): SyncQueue = queue ?: run {
        val uploader = Uploader(client(context), store(context), host ?: error("Geni tree host not installed"),
            prepare = PhotoScaler::scaled, photos = PhotoSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads),
            documents = DocumentSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads),
            videos = VideoSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads))
        SyncQueue(store(context), uploader, { GeniSettings.uploadPhotos(context) }, { host?.savedTree(it) }) { job, outcome ->
            val quiet = outcome is Outcome.Done || outcome is Outcome.Superseded || outcome is Outcome.Deferred
            val line = "Job ${job.id} of tree ${job.treeId} ${job.kind} ${logKey(job.key)}: $outcome"
            if (quiet) Timber.tag("GeniSync").i(line) else Timber.tag("GeniSync").w(line)
            if (outcome is Outcome.Failed) ErrorReports.uploadFailed(job.kind, outcome)
        }
            .also { queue -> uploader.onTreeEdited = queue::setLocal }
    }.also { queue = it }

    /** The upload queue if it can be made (the app glue installed the tree host), without making it fail. */
    fun queueOrNull(context: Context): SyncQueue? = if (host == null) null else queue(context)

    fun resolver(context: Context): ConflictResolver =
        ConflictResolver(client(context), store(context), host ?: error("Geni tree host not installed"), queue(context), ScreenConflictWords(context.applicationContext))

    fun loader(context: Context): GeniLoader {
        val treeHost = host ?: error("Geni tree host not installed")
        val store = store(context)
        return GeniLoader(
            client(context), store, treeHost,
            photos = PhotoSync(store, treeHost, photoGuard(context), feed = downloads),
            onPhotoError = { profileId, e -> Timber.tag("GeniSync").w(e, "Photo of $profileId not synced") },
            feed = downloads
        )
    }

    /** Photo sync over the process-wide deletion guard, for the app's own removals and edits. */
    fun photos(context: Context): PhotoSync = PhotoSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads)

    /** The large copies of the photos opened, in the app's cache. */
    fun largePhotos(context: Context): LargePhotos = LargePhotos(largePhotosDir(context), { client(context).photo(it) })

    /** Deletes the large copies of opened photos: after a logout, and with a deleted tree. */
    fun forgetLargePhotos(context: Context) {
        largePhotosDir(context).deleteRecursively()
    }

    private fun largePhotosDir(context: Context) = java.io.File(context.cacheDir, "geni_large_photos")

    /** Document sync over the process-wide deletion guard, for the app's own removals and edits. */
    fun documents(context: Context): DocumentSync = DocumentSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads)

    fun documentLoader(context: Context): DocumentLoader {
        val treeHost = host ?: error("Geni tree host not installed")
        val store = store(context)
        return DocumentLoader(client(context), store, DocumentSync(store, treeHost, photoGuard(context), feed = downloads), treeHost::mediaDir, downloads)
    }

    /** Video sync over the process-wide deletion guard, for the app's own removals and edits. */
    fun videos(context: Context): VideoSync = VideoSync(store(context), host ?: error("Geni tree host not installed"), photoGuard(context), feed = downloads)

    fun videoLoader(context: Context): VideoLoader {
        val treeHost = host ?: error("Geni tree host not installed")
        val store = store(context)
        return VideoLoader(client(context), store, VideoSync(store, treeHost, photoGuard(context), feed = downloads), treeHost::mediaDir, downloads)
    }

    fun albumLoader(context: Context): AlbumLoader {
        val treeHost = host ?: error("Geni tree host not installed")
        return AlbumLoader(client(context), store(context), PhotoSync(store(context), treeHost, photoGuard(context), feed = downloads), treeHost::mediaDir, downloads)
    }
}
