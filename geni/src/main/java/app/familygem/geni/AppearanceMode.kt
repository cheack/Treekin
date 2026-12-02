package app.familygem.geni

import androidx.appcompat.app.AppCompatDelegate

/**
 * The look of the app: Treekin's palette and diagram, light or dark.
 * [stored] is written to the preferences and must never change; [nightMode] is the AppCompat night mode to apply.
 */
enum class AppearanceMode(val stored: String, val nightMode: Int) {
    GENI_LIGHT("geni_light", AppCompatDelegate.MODE_NIGHT_NO),
    GENI_DARK("geni_dark", AppCompatDelegate.MODE_NIGHT_YES);

    /**
     * Always true: the Family Gem look that the old "original" value selected is gone, so every mode
     * has Treekin's palette and horizontal cards. Kept for the callers that still branch on it.
     */
    val isGeni: Boolean get() = true

    companion object {
        /** The appearance nobody has chosen yet. */
        val DEFAULT = GENI_LIGHT

        /** The mode saved as [stored]; a missing or unknown value (also the retired "original") is [DEFAULT]. */
        fun fromStored(value: String?): AppearanceMode = entries.firstOrNull { it.stored == value } ?: DEFAULT
    }
}
