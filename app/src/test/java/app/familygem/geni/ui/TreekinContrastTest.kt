package app.familygem.geni.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.familygem.geni.ui.theme.TreekinColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/** WCAG contrast of every foreground over every background it appears on in the components. */
class TreekinContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble(); val l2 = b.luminance().toDouble()
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private fun check(c: TreekinColors, name: String) {
        val text = 4.5
        val pairs = listOf(
            "onBackground/background" to (c.onBackground to c.background),
            "onBackground/surface" to (c.onBackground to c.surface),
            "onBackground/container" to (c.onBackground to c.container),
            "onSurfaceVariant/background" to (c.onSurfaceVariant to c.background),
            "onSurfaceVariant/surface" to (c.onSurfaceVariant to c.surface),
            "onSurfaceVariant/container" to (c.onSurfaceVariant to c.container),
            "primary/background" to (c.primary to c.background),
            "primary/surface" to (c.primary to c.surface),
            "onPrimary/primary" to (c.onPrimary to c.primary),
            "onPrimaryContainer/primaryContainer" to (c.onPrimaryContainer to c.primaryContainer),
            "onWarningContainer/warningContainer" to (c.onWarningContainer to c.warningContainer),
            "onErrorContainer/errorContainer" to (c.onErrorContainer to c.errorContainer),
            "error/background" to (c.error to c.background),
            "error/surface" to (c.error to c.surface),
            "onBackground/navigation" to (c.onBackground to c.navigation),
            "onSurfaceVariant/navigation" to (c.onSurfaceVariant to c.navigation)
        ) + c.portraits.mapIndexed { i, p -> "portraitText/portrait$i" to (c.portraitText to p) }
        val failed = pairs.filter { ratio(it.second.first, it.second.second) < text }.map { "$name ${it.first} %.2f".format(ratio(it.second.first, it.second.second)) }
        assertTrue("Text pairs below 4.5:1: $failed", failed.isEmpty())
        // Borders of controls and the icons that carry meaning need 3:1 against what they sit on
        val strong = ratio(c.outlineStrong, c.background)
        assertTrue("$name outlineStrong/background %.2f below 3:1".format(strong), strong >= 3.0)
    }

    @Test fun light() = check(TreekinColors.light, "light")
    @Test fun dark() = check(TreekinColors.dark, "dark")
}
