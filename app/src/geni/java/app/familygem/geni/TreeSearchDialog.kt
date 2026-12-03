package app.familygem.geni

import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import app.familygem.Global
import app.familygem.R
import app.familygem.U
import app.familygem.geni.people.PeopleSearch
import org.folg.gedcom.model.Gedcom

/** Find a person in the tree: every person of the open GEDCOM, also those beyond the generations the diagram shows. */
object TreeSearchDialog {

    private const val LIMIT = 50

    class Hit(val id: String, val label: String)

    /** People whose names contain every word of [query], by name, at most [LIMIT]. */
    fun find(gedcom: Gedcom?, query: String): List<Hit> {
        val words = PeopleSearch.words(query)
        return (gedcom?.people ?: emptyList()).mapNotNull { person ->
            val names = person.names.joinToString(" ") { U.firstAndLastName(it, " ") }.lowercase()
            if (words.all { names.contains(it) }) {
                val name = U.properName(person, false).replace('\n', ' ').trim().ifEmpty { person.id }
                val dates = U.twoDates(person, false).replace('\n', ' ').trim()
                Hit(person.id, if (dates.isEmpty()) name else "$name · $dates")
            } else null
        }.sortedBy { it.label.lowercase() }.take(LIMIT)
    }

    fun show(context: Context, host: TreeChrome.Host) {
        val dp = context.resources.displayMetrics.density
        val field = EditText(context).apply {
            setHint(R.string.geni_tree_search)
            setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        val none = TextView(context).apply {
            setText(R.string.geni_tree_search_none)
            setPadding((8 * dp).toInt(), (16 * dp).toInt(), (8 * dp).toInt(), (16 * dp).toInt())
            visibility = View.GONE
        }
        val list = ListView(context)
        val adapter = ArrayAdapter<String>(context, android.R.layout.simple_list_item_1)
        list.adapter = adapter
        var hits = emptyList<Hit>()
        fun refresh() {
            hits = find(Global.gc, field.text.toString())
            adapter.clear()
            adapter.addAll(hits.map { it.label })
            none.visibility = if (hits.isEmpty()) View.VISIBLE else View.GONE
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * dp).toInt(), (8 * dp).toInt(), (20 * dp).toInt(), 0)
            addView(field, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(none)
            addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (320 * dp).toInt()))
        }
        val dialog = AlertDialog.Builder(context).setTitle(R.string.geni_tree_search).setView(content).setNegativeButton(android.R.string.cancel, null).create()
        field.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) = refresh()
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
        list.setOnItemClickListener { _, _, position, _ ->
            val hit = hits.getOrNull(position) ?: return@setOnItemClickListener
            // The person may have been deleted while the dialog was open: then stay and show the new results
            if (host.select(hit.id)) dialog.dismiss() else refresh()
        }
        refresh()
        dialog.show()
        // The dialog theme is upstream's: the accent comes from the Treekin palette
        val primary = GeniDiagram.palette(context).primary
        field.backgroundTintList = android.content.res.ColorStateList.valueOf(primary)
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(primary)
    }
}
