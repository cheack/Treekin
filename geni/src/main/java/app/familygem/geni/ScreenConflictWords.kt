package app.familygem.geni

import android.content.Context
import app.familygem.geni.sync.ConflictWords

/** The conflict screen's words in the app's language; dates are written out by the app, as on the Profile screen. */
internal class ScreenConflictWords(private val context: Context) : ConflictWords {
    override fun date(gedcom: String) = runCatching { Geni.host?.dateText(gedcom) }.getOrNull() ?: gedcom
    override val deceased: String get() = context.getString(R.string.geni_conflict_deceased)
    override fun born(surname: String) = context.getString(R.string.geni_conflict_born, surname)
    override fun displayName(name: String) = context.getString(R.string.geni_conflict_display_name, name)
    override fun nicknames(names: String) = context.getString(R.string.geni_conflict_nicknames, names)
}
