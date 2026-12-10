package app.familygem.geni.edit

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import app.familygem.DetailActivity
import app.familygem.Memory
import app.familygem.geni.GeniLocations
import app.familygem.geni.R
import app.familygem.geni.map.GeniMapper
import app.familygem.geni.ui.ScreenHost
import app.familygem.geni.ui.theme.TreekinTheme
import app.familygem.util.TreeUtil
import com.google.gson.Gson
import org.folg.gedcom.model.EventFact
import org.folg.gedcom.model.Family
import org.folg.gedcom.model.Person
import java.util.WeakHashMap
import app.familygem.R as AppR

/** The event being edited from Facts, kept across recreation (as JSON across a process restart). */
class EventEditorViewModel(private val handle: SavedStateHandle) : ViewModel() {
    var draft by mutableStateOf<EventDraft?>(handle.get<Bundle>(KEY)?.getString(KEY)?.let { runCatching { gson.fromJson(it, EventDraft::class.java) }.getOrNull() })
    var errors by mutableStateOf<Set<EventError>>(emptySet())

    /** "All details" uncovered the detail screen underneath. */
    var hidden by mutableStateOf(handle.get<Boolean>(HIDDEN) ?: false)

    init {
        handle.setSavedStateProvider(KEY) { Bundle().apply { draft?.let { putString(KEY, gson.toJson(it)) } } }
    }

    fun hide(value: Boolean) {
        hidden = value
        handle[HIDDEN] = value
    }

    companion object {
        private const val KEY = "app.familygem.geni.editEvent"
        private const val HIDDEN = "app.familygem.geni.editEvent.hidden"
        private val gson = Gson()
    }
}

/**
 * The Compose event editor over `EventActivity` for a fact synced with Geni (opened from Facts, a family card, or chosen in the event
 * menu): date, structured place, the occupation's value or the cause of a death, and a new local note. Done writes the changes to the
 * fact and saves its record; Back leaves without writing. "All details" uncovers upstream's detail screen underneath, where the notes,
 * sources, media, other populated fields, extensions and Delete stay; Back there brings the editor again, rebuilt from the fact.
 */
object EventEditorHost {

    private class Holder(val view: ComposeView, val content: View?) {
        lateinit var back: OnBackPressedCallback
    }

    private val holders = WeakHashMap<DetailActivity, Holder>()

    /** Called by `GeniFacts.placeFields` each time the detail screen is (re)built for a synced fact. */
    fun attach(activity: DetailActivity, event: EventFact) {
        val model = ViewModelProvider(activity)[EventEditorViewModel::class.java]
        if (model.draft == null) model.draft = draftOf(activity, event)
        if (holders.containsKey(activity)) return
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val view = ComposeView(activity).apply {
            isClickable = true
            isFocusable = false // Clickable makes a view focusable: the keyboard goes to the editor's controls instead
            elevation = 100f // Above the toolbar and the floating button of the detail screen
        }
        val holder = Holder(view, root.getChildAt(0))
        @Suppress("DEPRECATION") // The editor pads itself for the keyboard: the window must resize, not pan the header out of sight
        activity.window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        holders[activity] = holder
        activity.lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) {
                holders.remove(activity)
            }
        })
        holder.back = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = show(activity, model, holder)
        }
        // Registered after DetailActivity's own callback (added at the end of its onCreate, after this first format): the last one added runs
        // first, so Back from "All details" brings the editor back before the activity steps the event out of Memory
        root.post { if (!activity.isDestroyed) activity.onBackPressedDispatcher.addCallback(activity, holder.back) }
        val family = Memory.getLeaderObject() is Family
        ScreenHost.setContent(view) {
            CompositionLocalProvider(LocalContentColor provides TreekinTheme.colors.onBackground) {
                val draft = model.draft
                if (draft != null) Column(Modifier.fillMaxSize().background(TreekinTheme.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    EditHeader(activity.title?.toString() ?: eventLabel(draft.tag), EditIcons.back, stringResource(R.string.geni_edit_back),
                        { activity.onBackPressedDispatcher.onBackPressed() }, stringResource(AppR.string.done), { done(activity, model) })
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = EditDimens.gutter).padding(top = 8.dp, bottom = 24.dp)) {
                        EventEditorCards(draft, model.errors, { model.draft = it; model.errors = emptySet() },
                            EventEditorOptions(value = draft.tag == "OCCU", cause = draft.tag == "DEAT" && !family, onLocal = { hide(model, holder) }))
                    }
                }
            }
        }
        root.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        if (model.hidden) hide(model, holder) else app.familygem.geni.ui.Covered.set(holder.content, true)
    }

    private fun draftOf(activity: DetailActivity, event: EventFact): EventDraft {
        val (lookup, family) = lookup(activity)
        return EventDraft.of(event.tag, event, GeniLocations.baseline(lookup.snapshot, event.tag, family))
    }

    /** Geni's last version of the record the event belongs to, and whether it is a family. */
    private fun lookup(activity: DetailActivity): Pair<GeniLocations.Lookup, Boolean> {
        val leader = Memory.getLeaderObject()
        val id = (leader as? Family)?.id ?: (leader as? Person)?.id
        return GeniLocations.lookup(activity, id) to (leader is Family)
    }

    private fun hide(model: EventEditorViewModel, holder: Holder) {
        model.hide(true)
        holder.view.visibility = View.GONE
        app.familygem.geni.ui.Covered.set(holder.content, false)
        holder.back.isEnabled = true
    }

    private fun show(activity: DetailActivity, model: EventEditorViewModel, holder: Holder) {
        model.hide(false)
        holder.back.isEnabled = false
        holder.view.visibility = View.VISIBLE
        app.familygem.geni.ui.Covered.set(holder.content, true)
        // The details may have changed the fact: the editor takes it again, with the user's pending edits over it
        val event = Memory.getLastObject() as? EventFact
        if (event != null) model.draft = model.draft?.rebasedOn(draftOf(activity, event)) ?: draftOf(activity, event)
        model.errors = emptySet()
    }

    /** Done: the changes go to the fact and its record is saved; errors keep the editor open. */
    private fun done(activity: DetailActivity, model: EventEditorViewModel) {
        val draft = model.draft ?: return
        val event = Memory.getLastObject() as? EventFact ?: return
        val (lookup, family) = lookup(activity)
        val baseline = GeniLocations.baseline(lookup.snapshot, event.tag, family)
        val errors = draft.errors(GeniLocations.effective(event, baseline), lookup.unavailable && GeniMapper.getLocation(event) == null)
        if (errors.isNotEmpty()) {
            model.errors = errors
            return
        }
        if (draft.changed) {
            draft.applyTo(event, baseline, lookup.unavailable)
            TreeUtil.save(true, Memory.getLeaderObject())
        }
        activity.onBackPressedDispatcher.onBackPressed()
    }
}
