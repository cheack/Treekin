package app.familygem.geni.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The color tokens are frozen: [TreekinPalette] must hold exactly the values of the "Colors" table in
 * docs/superpowers/plans/ui-foundation/tokens.md, so a color changed in the code or in the table alone fails here.
 */
class TreekinPaletteFrozenTest {

    /** Role to (light, dark) from the table, for example `primary` to (`#2E6A3F`, `#9CDDAA`). */
    private val table: Map<String, Pair<String, String>> by lazy {
        val doc = File("../docs/superpowers/plans/ui-foundation/tokens.md").readText()
        val section = doc.substringAfter("## Colors").substringBefore("\n## ")
        Regex("""^\| `(\w+)` \| `(#[0-9A-F]{6})` \| `(#[0-9A-F]{6})` \|$""", RegexOption.MULTILINE).findAll(section)
            .associate { it.groupValues[1] to (it.groupValues[2] to it.groupValues[3]) }
    }

    private fun roles(p: TreekinPalette): Map<String, Int> = mapOf(
        "background" to p.background, "onBackground" to p.onBackground, "surface" to p.surface, "onSurfaceVariant" to p.onSurfaceVariant,
        "container" to p.container, "primary" to p.primary, "onPrimary" to p.onPrimary, "primaryContainer" to p.primaryContainer,
        "onPrimaryContainer" to p.onPrimaryContainer, "warningContainer" to p.warningContainer, "onWarningContainer" to p.onWarningContainer,
        "error" to p.error, "onError" to p.onError, "errorContainer" to p.errorContainer, "onErrorContainer" to p.onErrorContainer,
        "outline" to p.outline, "outlineStrong" to p.outlineStrong, "navigation" to p.navigation, "portraitText" to p.portraitText
    ) + p.portraits.mapIndexed { index, color -> "portrait${index + 1}" to color }

    private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

    @Test fun everyRoleIsInTheTable() {
        assertEquals(roles(TreekinPalette.LIGHT).keys, table.keys)
    }

    @Test fun lightMatchesTheTable() {
        for ((role, color) in roles(TreekinPalette.LIGHT)) {
            assertEquals("light $role", table.getValue(role).first, hex(color))
            assertEquals("light $role is opaque", 0xFF, color ushr 24)
        }
    }

    @Test fun darkMatchesTheTable() {
        for ((role, color) in roles(TreekinPalette.DARK)) {
            assertEquals("dark $role", table.getValue(role).second, hex(color))
            assertEquals("dark $role is opaque", 0xFF, color ushr 24)
        }
    }

    /** The AppCompat widgets (dialog buttons above all) take the palette's primary through the XML overlay. */
    @Test fun widgetAccentIsThePrimary() {
        val xml = File("src/main/res/values/geni_palette.xml").readText()
        fun color(name: String) = Regex("""<color name="$name">(#[0-9A-F]{6})</color>""").find(xml)!!.groupValues[1]
        assertEquals(hex(TreekinPalette.LIGHT.primary), color("geni_light_widget_accent"))
        assertEquals(hex(TreekinPalette.DARK.primary), color("geni_dark_widget_accent"))
    }
}
