package app.familygem.geni.ui.theme

import androidx.appcompat.app.AppCompatDelegate

/**
 * Light, Dark or System for the Compose screens, read from the stored appearance preference.
 * `geni_light` and `geni_dark` keep their meaning; the retired `original` value means System here. A missing or unknown value is Light,
 * as for the View screens ([app.familygem.geni.AppearanceMode.fromStored]).
 */
enum class TreekinThemeMode {
    LIGHT, DARK, SYSTEM;

    /** The AppCompat night mode of this mode: the one place that turns the stored preference into what the activities follow. */
    val nightMode: Int
        get() = when (this) {
            LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            DARK -> AppCompatDelegate.MODE_NIGHT_YES
            SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }

    /** True when the screens use the dark colors, given whether the device is in dark mode. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        LIGHT -> false
        DARK -> true
        SYSTEM -> systemDark
    }

    companion object {
        fun fromStored(value: String?): TreekinThemeMode = when (value) {
            "geni_dark" -> DARK
            "original" -> SYSTEM
            else -> LIGHT
        }
    }
}
