package app.familygem.geni.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.familygem.Settings

/**
 * What the Tree view settings screen shows: the five generation sliders on the linear 0..9 scale and the three switches.
 * The sliders keep upstream's links (no siblings or cousins without an ancestor, no uncles beyond the ancestors, cousins come with uncles).
 */
class TreeSettingsState {
    var ancestors by mutableIntStateOf(0)
    var uncles by mutableIntStateOf(0)
    var descendants by mutableIntStateOf(0)
    var siblings by mutableIntStateOf(0)
    var cousins by mutableIntStateOf(0)
    var partners by mutableStateOf(true)
    var numbers by mutableStateOf(true)
    var duplicates by mutableStateOf(false)

    fun moveAncestors(i: Int) {
        ancestors = i
        if (i < uncles) uncles = i
        if (i == 0) { siblings = 0; cousins = 0 }
    }

    fun moveUncles(i: Int) {
        uncles = i
        if (i > ancestors) ancestors = i
    }

    fun moveSiblings(i: Int) {
        siblings = i
        if (i > 0 && ancestors == 0) ancestors = 1
    }

    fun moveCousins(i: Int) {
        cousins = i
        if (i > 0 && ancestors == 0) ancestors = 1
    }

    /** The release of a slider: uncles bring one cousin generation, and cousins one uncle generation. */
    fun finishUncles() { if (uncles > 0 && cousins == 0) cousins = 1 }
    fun finishCousins() { if (cousins > 0 && uncles == 0) uncles = 1 }

    fun read(settings: Settings.DiagramSettings) {
        ancestors = decode(settings.ancestors)
        uncles = decode(settings.uncles)
        descendants = decode(settings.descendants)
        siblings = decode(settings.siblings)
        cousins = decode(settings.cousins)
        partners = settings.spouses
        numbers = settings.numbers
        duplicates = settings.duplicates
    }

    fun write(settings: Settings.DiagramSettings) {
        settings.ancestors = convert(ancestors)
        settings.uncles = convert(uncles)
        settings.descendants = convert(descendants)
        settings.siblings = convert(siblings)
        settings.cousins = convert(cousins)
        settings.spouses = partners
        settings.numbers = numbers
        settings.duplicates = duplicates
    }

    /** Upstream's defaults (`Settings.DiagramSettings.init`, not visible from here). */
    fun reset() {
        ancestors = 3; uncles = 2; descendants = 3; siblings = 2; cousins = 1
        partners = true; numbers = true; duplicates = false
    }

    companion object {
        /** Stored value (1 2 3 4 5 10 20 50 100) to the slider scale (1 2 3 4 5 6 7 8 9). */
        fun decode(i: Int) = when (i) { 100 -> 9; 50 -> 8; 20 -> 7; 10 -> 6; else -> i }

        /** Slider scale to the stored value. */
        fun convert(i: Int) = when (i) { 6 -> 10; 7 -> 20; 8 -> 50; 9 -> 100; else -> i }

        /** The last step shows everyone. */
        const val ALL = 9
    }
}
