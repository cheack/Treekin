package app.familygem.geni.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.familygem.geni.ui.theme.TreekinMotion
import app.familygem.geni.ui.theme.TreekinShapes
import app.familygem.geni.ui.theme.TreekinSpacing
import app.familygem.geni.ui.theme.TreekinTypography
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The type, spacing, radius and motion tokens are frozen: the code must hold exactly the values of the tables in
 * docs/superpowers/plans/ui-foundation/tokens.md (colors are checked by `TreekinPaletteFrozenTest` in `:geni`).
 */
class TreekinTokensFrozenTest {

    private val doc by lazy { File("../docs/superpowers/plans/ui-foundation/tokens.md").readText() }

    /** The rows of the table under [heading]: the first cell (without backticks) to the other cells. */
    private fun table(heading: String): Map<String, List<String>> =
        doc.substringAfter("## $heading").substringBefore("\n## ").lines()
            .filter { it.startsWith("| `") }
            .associate { line -> line.trim('|').split('|').map { it.trim().trim('`') }.let { it[0] to it.drop(1) } }

    @Test fun typeMatchesTheTable() {
        val t = TreekinTypography(FontFamily.Default)
        val styles: Map<String, TextStyle> = mapOf("display" to t.display, "title" to t.title, "section" to t.section, "body" to t.body,
            "bodyStrong" to t.bodyStrong, "supporting" to t.supporting, "supportingStrong" to t.supportingStrong, "caption" to t.caption, "label" to t.label)
        val rows = table("Type")
        assertEquals(styles.keys, rows.keys)
        for ((name, style) in styles) {
            val (size, lineHeight, weight, spacing) = rows.getValue(name)
            assertEquals("$name size", size.toFloat(), style.fontSize.value)
            assertEquals("$name line height", lineHeight.toFloat(), style.lineHeight.value)
            assertEquals("$name weight", weight.toInt(), style.fontWeight!!.weight)
            assertEquals("$name letter spacing", spacing.toFloat(), style.letterSpacing.value)
        }
    }

    @Test fun spacingMatchesTheTable() {
        val s = TreekinSpacing
        val tokens = mapOf("xxs" to s.xxs, "xs" to s.xs, "s" to s.s, "m" to s.m, "m14" to s.m14, "l" to s.l, "xl" to s.xl, "xxl" to s.xxl,
            "screen" to s.screen, "touchTarget" to s.touchTarget)
        val rows = table("Spacing")
        assertEquals(tokens.keys, rows.keys)
        for ((name, value) in tokens) assertEquals(name, rows.getValue(name)[0].toFloat().dp, value)
    }

    @Test fun radiiMatchTheTable() {
        val r = table("Corner radii").mapValues { it.value[0].toFloat().dp }
        assertEquals(setOf("field", "row", "card", "sheet", "tile"), r.keys)
        assertEquals(RoundedCornerShape(r.getValue("field")), TreekinShapes.field)
        assertEquals(RoundedCornerShape(r.getValue("row")), TreekinShapes.row)
        assertEquals(RoundedCornerShape(r.getValue("card")), TreekinShapes.card)
        assertEquals(RoundedCornerShape(topStart = r.getValue("sheet"), topEnd = r.getValue("sheet")), TreekinShapes.sheet)
        assertEquals(RoundedCornerShape(r.getValue("tile")), TreekinShapes.tile)
        assertEquals(CircleShape, TreekinShapes.chip)
        assertEquals(CircleShape, TreekinShapes.portrait)
    }

    @Test fun motionMatchesTheTable() {
        val rows = table("Motion")
        assertEquals(setOf("state", "navigation"), rows.keys)
        val motion = TreekinMotion(reduced = false)
        assertEquals(rows.getValue("state")[0].toInt(), motion.state)
        assertEquals(rows.getValue("navigation")[0].toInt(), motion.navigation)
        TreekinMotion(reduced = true).let { assertEquals(0, it.state); assertEquals(0, it.navigation) }
    }
}
