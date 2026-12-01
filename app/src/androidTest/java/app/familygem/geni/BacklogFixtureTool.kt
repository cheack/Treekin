package app.familygem.geni

import android.content.Intent
import androidx.appcompat.app.AppCompatDelegate
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.geni.sync.DownloadKind
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.TreeWait
import app.familygem.geni.sync.UploadJob
import app.familygem.geni.ui.GeniSyncBacklogActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Not a test: opens the Sync backlog on the rows of the Sync backlog artboard (a conflict, three waiting changes, a download at 42 of 120)
 * and keeps it open for `-e backlogHold <seconds>`, so that it can be driven and captured with adb. Skipped without the argument.
 * `-e backlogRetry 1` puts the tree on a retry wait, `-e backlogLogin 1` on a missing login. `-e backlogLive 1` advances the download
 * every second and, after five seconds, fails the waiting change of Anna Orlova (it moves to the attention section).
 * `-e backlogEmpty 1` shows no rows at all. `-e backlogDark 1` uses the Geni Dark appearance for the run.
 */
@RunWith(AndroidJUnit4::class)
class BacklogFixtureTool {

    private fun job(treeId: Int, key: String, kind: JobKind, label: String, state: JobState = JobState.PENDING) =
        UploadJob(treeId = treeId, key = "fixture:$key", kind = kind, geniId = "profile-$key", personGedcomId = "I1", params = emptyList(), label = label,
            localHash = 0, state = state)

    @Test
    fun hold() {
        val args = InstrumentationRegistry.getArguments()
        val seconds = args.getString("backlogHold")?.toLongOrNull()
        assumeTrue("not requested", seconds != null)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GeniGlue.install()
        val treeId = Global.settings.openTree
        assumeTrue("needs an open tree", Global.settings.currentTree != null)
        val store = Geni.store(context)
        // The jobs of the emulator that the run dismisses, noted in a file before the first change: a run that dies midway is repaired by the next one
        val marker = File(context.filesDir, "backlog_fixture_dismissed")
        fun repair() = runBlocking {
            val noted = if (marker.exists()) marker.readLines().mapNotNull { it.split(':').takeIf { p -> p.size == 2 } }.associate { it[0].toLong() to it[1] } else emptyMap()
            store.jobs(treeId).forEach { job ->
                if (job.key.startsWith("fixture:")) store.deleteJob(job.id)
                else noted[job.id]?.let { state -> if (job.state == JobState.DISMISSED) store.saveJob(job.copy(state = JobState.valueOf(state))) }
            }
            marker.delete()
        }
        val appearance = GeniSettings.appearance(context)
        fun choose(mode: AppearanceMode) {
            GeniSettings.setAppearance(context, mode)
            InstrumentationRegistry.getInstrumentation().runOnMainSync { AppCompatDelegate.setDefaultNightMode(mode.nightMode) }
        }
        val scope = CoroutineScope(Dispatchers.Default)
        try {
            repair()
            // Old failed jobs of the emulator would show among the fixture rows: dismissed for the run
            val others = runBlocking { store.jobs(treeId).filter { it.state != JobState.DISMISSED } }
            marker.writeText(others.joinToString("\n") { "${it.id}:${it.state.name}" })
            runBlocking { others.forEach { store.saveJob(it.copy(state = JobState.DISMISSED)) } }
            val empty = args.getString("backlogEmpty") != null
            if (!empty) runBlocking {
                listOf(
                    job(treeId, "conflict", JobKind.UPDATE_PROFILE, "Nikolai Petrov", JobState.CONFLICT),
                    job(treeId, "mary", JobKind.ADD_CHILD, "Mary Ann Petrova"),
                    job(treeId, "anna", JobKind.UPDATE_PROFILE, "Anna Orlova"),
                    job(treeId, "photo", JobKind.TAG_PHOTO, "Photo \"Graduation\"")
                ).forEach { store.saveJob(it) }
            }
            if (args.getString("backlogRetry") != null) Geni.uploadWaits.set(treeId, TreeWait.Retry(System.currentTimeMillis() + 30_000))
            if (args.getString("backlogLogin") != null) Geni.uploadWaits.set(treeId, TreeWait.NeedsLogin)
            if (args.getString("backlogDark") != null) choose(AppearanceMode.GENI_DARK)
            if (!empty) scope.launch {
                Geni.downloads.track(treeId, DownloadKind.KEEP_OFFLINE, null) { progress ->
                    progress.total(120)
                    repeat(42) { progress.step() }
                    val live = args.getString("backlogLive") != null
                    var second = 0
                    while (true) {
                        delay(1000)
                        second++
                        if (live) progress.step()
                        if (live && second == 5) store.jobs(treeId).firstOrNull { it.key == "fixture:anna" }?.let { store.saveJob(it.copy(state = JobState.FAILED)) }
                    }
                }
            }
            ActivityScenario.launch<GeniSyncBacklogActivity>(Intent(context, GeniSyncBacklogActivity::class.java)).use {
                Thread.sleep(seconds!! * 1000)
            }
        } finally {
            scope.cancel()
            choose(appearance)
            Geni.uploadWaits.set(treeId, null)
            repair()
        }
    }
}
