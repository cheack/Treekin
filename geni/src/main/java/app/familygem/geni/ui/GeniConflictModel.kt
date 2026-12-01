package app.familygem.geni.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.familygem.geni.Geni
import app.familygem.geni.sync.FieldConflict
import app.familygem.geni.sync.GONE
import app.familygem.geni.sync.JobKind
import app.familygem.geni.sync.JobState
import app.familygem.geni.sync.UploadJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** What the user chose so far for one conflict job: kept while the screen is closed and opened again in the same run of the app. */
class ConflictDraft(val fields: Map<String, FieldConflict>, val keepMine: Set<String>, val review: Set<String> = emptySet()) {

    /**
     * The choices for [now]: a group whose two values are still the ones the user saw keeps its choice, a group whose values
     * changed goes back to Geni's value and is listed for review, a new group starts on Geni's value.
     */
    fun restore(now: List<FieldConflict>): Pair<Set<String>, Set<String>> {
        val kept = mutableSetOf<String>()
        val review = mutableSetOf<String>()
        for (field in now) {
            val before = fields[field.group] ?: continue
            if (before == field) {
                if (field.group in this.review) review += field.group // Not chosen again yet: still to be looked at
                else if (field.group in keepMine) kept += field.group
            } else review += field.group
        }
        return kept to review
    }
}

/** The conflict screen's state: it outlives a rotation, so the values are not fetched again and a submission is not interrupted. */
class GeniConflictModel(app: Application) : AndroidViewModel(app) {

    sealed interface Phase {
        data object Loading : Phase
        /** The job is resolved, planned away or gone. */
        data object Unavailable : Phase
        /** Loading failed: offline, or Geni's answer. */
        data class Failed(val offline: Boolean, val message: String?) : Phase
        /** The profile was deleted or merged on Geni: keep it as a local person or remove it. */
        data object Gone : Phase
        data class Ready(val fields: List<FieldConflict>) : Phase
    }

    data class SubmitError(val offline: Boolean, val message: String?)

    data class State(
        val phase: Phase = Phase.Loading,
        val label: String? = null,
        val union: Boolean = false,
        val keepMine: Set<String> = emptySet(),
        /** Groups whose values changed since the user chose: back on Geni's value, to be looked at again. */
        val review: Set<String> = emptySet(),
        val submitting: Boolean = false,
        val error: SubmitError? = null,
        val done: Boolean = false
    )

    private companion object {
        /** One draft per conflict job (tree, job ID). */
        val drafts = HashMap<Pair<Int, Long>, ConflictDraft>()
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    private val app get() = getApplication<Application>()
    private var key: Pair<Int, Long>? = null
    private var job: UploadJob? = null
    private var started = false
    /** What the last submission was, to repeat exactly that after an error. */
    private var lastGone: Boolean? = null

    fun start(treeId: Int, jobId: Long, label: String?) {
        if (started) return
        started = true
        key = treeId to jobId
        _state.update { it.copy(label = label) }
        load()
    }

    /** Fetches the job and Geni's current values again; the user's choices stay where the values are the same. */
    fun reload() {
        if (_state.value.submitting) return
        saveDraft()
        _state.update { it.copy(phase = Phase.Loading, error = null) }
        load()
    }

    private fun load() {
        val (treeId, jobId) = key ?: return
        viewModelScope.launch {
            try {
                val current = Geni.store(app).allJobs().firstOrNull { it.id == jobId && it.treeId == treeId }
                if (current == null || current.state != JobState.CONFLICT) {
                    job = null
                    drafts.remove(key)
                    return@launch _state.update { it.copy(phase = Phase.Unavailable) }
                }
                job = current
                val fields = Geni.resolver(app).details(current)
                if (fields.singleOrNull()?.group == GONE) {
                    return@launch _state.update { it.copy(phase = Phase.Gone, label = current.label, union = false) }
                }
                val (kept, review) = drafts[key]?.restore(fields) ?: (emptySet<String>() to emptySet())
                _state.update {
                    it.copy(phase = Phase.Ready(fields), label = current.label, union = current.kind == JobKind.UPDATE_UNION, keepMine = kept, review = review)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(phase = Phase.Failed(e is IOException, e.message)) }
            }
        }
    }

    fun choose(group: String, mine: Boolean) {
        _state.update {
            if (it.submitting) it else it.copy(keepMine = if (mine) it.keepMine + group else it.keepMine - group, review = it.review - group)
        }
        saveDraft()
    }

    /** Remembers the choices for the next visit. */
    fun saveDraft() {
        val ready = _state.value.phase as? Phase.Ready ?: return
        drafts[key ?: return] = ConflictDraft(ready.fields.associateBy { it.group }, _state.value.keepMine, _state.value.review)
    }

    /** Repeats the last submission after an error. */
    fun retry() = submit(lastGone)

    /** Applies the choices of a profile with field conflicts, or [keepGone] (required then) for a deleted or merged profile. */
    fun submit(keepGone: Boolean? = null) {
        val current = job ?: return
        val state = _state.value
        if (state.submitting || state.done) return
        val shown: Set<String>
        val keep: Set<String>
        when (val phase = state.phase) {
            is Phase.Ready -> {
                shown = phase.fields.map { it.group }.toSet()
                keep = state.keepMine.intersect(shown)
            }
            Phase.Gone -> {
                if (keepGone == null) return // Never a default: removing the person needs its own tap
                shown = setOf(GONE)
                keep = if (keepGone == true) setOf(GONE) else emptySet()
            }
            else -> return
        }
        lastGone = keepGone
        val reviewed = (state.phase as? Phase.Ready)?.fields
        _state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            try {
                Geni.resolver(app).resolve(current, keep, shown, reviewed)
                drafts.remove(key)
                _state.update { it.copy(submitting = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(submitting = false, error = SubmitError(e is IOException, e.message)) }
            } finally {
                Geni.resumeUploads?.invoke() // Also when the screen closed during the resolution; safe to repeat
            }
        }
    }
}
