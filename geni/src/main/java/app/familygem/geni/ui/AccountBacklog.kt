package app.familygem.geni.ui

import android.content.Context
import app.familygem.geni.Geni
import app.familygem.geni.backlog.BacklogSummary
import app.familygem.geni.backlog.SyncBacklog
import app.familygem.geni.sync.QueueStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import timber.log.Timber

/** The live summary of the sync backlog for the Account screen: the same rows as the backlog screen, only counted. */
internal object AccountBacklog {

    /** Emits again whenever jobs, uploads or downloads change; null when the backlog cannot be read. */
    fun summary(app: Context): Flow<BacklogSummary?> = flow<BacklogSummary?> {
        val store = Geni.store(app)
        val queue = Geni.queueOrNull(app)
        val rows = combine(store.observeJobs(), queue?.status ?: MutableStateFlow(QueueStatus()), Geni.uploadWaits.waits, Geni.downloads.tasks) { jobs, status, waits, downloads ->
            SyncBacklog.build(jobs, status, waits, downloads) { queue?.waitReason(it) }
        }
        emitAll(rows.map { items ->
            // A deleted tree's rows go with it, as on the backlog screen
            val host = Geni.host
            BacklogSummary.of(items.filter { host?.treeExists(it.treeId) != false && !Geni.isCleaning(it.treeId) }, offline = false)
        })
    }.flowOn(Dispatchers.IO).catch { e ->
        if (e is CancellationException) throw e
        Timber.tag("GeniSync").e(e, "Sync backlog not read")
        emit(null)
    }
}
