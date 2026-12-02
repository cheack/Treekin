package app.familygem.geni

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals

/**
 * Drives the Compose Edit profile and event editors through the semantics of the production screens (their test tags):
 * `field:<key>` for the profile fields (`first`, `middle`, `last`, `birthSurname`, `title`, `suffix`, `nicknames`, `display`,
 * `occupation`, `about`, `email`, `cause`, `dead`, `public`), `row:<TAG>` for the life events, `locale:<code>` for the languages,
 * `localeField:<key>`, `date:start|end:day|month|year|circa`, `place:<key>`, `event:value|cause|note`, `sex:M|F|U`, `lineage:*`,
 * and `edit:action` (Save or Done) and `edit:back` (Close or Back) in the header.
 */
class EditProfileRobot(private val rule: ComposeTestRule) {

    fun node(tag: String): SemanticsNodeInteraction = rule.onNodeWithTag(tag, useUnmergedTree = true)

    /** False also when the screen has no Compose content at all (upstream's View form of an ordinary tree). */
    fun exists(tag: String): Boolean = try {
        rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    } catch (e: IllegalStateException) {
        if (e.message?.startsWith("No compose hierarchies") == true) false else throw e
    }

    fun waitFor(tag: String) = rule.waitUntil(5000) { exists(tag) }

    /** Scrolls the node into view when it is in a scrolling column (the header is not). */
    private fun SemanticsNodeInteraction.shown(): SemanticsNodeInteraction = apply { runCatching { performScrollTo() } }

    fun type(tag: String, text: String) {
        waitFor(tag)
        node(tag).shown().performTextReplacement(text)
        rule.waitForIdle()
    }

    fun tap(tag: String) {
        waitFor(tag)
        node(tag).shown().performClick()
        rule.waitForIdle()
    }

    fun tapText(text: String) {
        rule.onNodeWithText(text, useUnmergedTree = true).shown().performClick()
        rule.waitForIdle()
    }

    /** The text in an input. */
    fun text(tag: String): String {
        waitFor(tag)
        return node(tag).fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    }

    fun assertText(tag: String, expected: String) = assertEquals(tag, expected, text(tag))

    fun assertOn(tag: String, on: Boolean) {
        waitFor(tag)
        if (on) node(tag).shown().assertIsOn() else node(tag).shown().assertIsOff()
    }

    fun assertEnabled(tag: String, enabled: Boolean) {
        waitFor(tag)
        node(tag).shown().assert(SemanticsMatcher("enabled = $enabled") { (SemanticsProperties.Disabled !in it.config) == enabled })
    }

    /** All the texts of a node with what it merges (a row's title and summary). */
    fun texts(tag: String): List<String> {
        waitFor(tag)
        // A row merges its texts; a text inside a merged row is only found in the unmerged tree
        val merged = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().firstOrNull() ?: node(tag).fetchSemanticsNode()
        return merged.config.getOrNull(SemanticsProperties.Text).orEmpty().map(AnnotatedString::text)
    }

    /** Save or Done. */
    fun action() = tap("edit:action")

    /** Close or Back of the header. */
    fun back() = tap("edit:back")

    /** Sets the year of one end of the date in the open event editor. */
    fun year(end: String, year: String) = type("date:$end:year", year)
}
