package app.familygem.geni

import android.view.View
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.familygem.Global
import app.familygem.R
import app.familygem.main.DiagramFragment
import app.familygem.main.MainActivity
import org.hamcrest.CoreMatchers.allOf
import org.hamcrest.CoreMatchers.containsString
import org.hamcrest.CoreMatchers.not
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Tree around the diagram: search, parent-family choice, zoom bounds, center, the selected person's panel and Profile, the Adopted and
 * Foster badges per family, and the empty and one-person trees. Each test builds its own throwaway Petrov tree and deletes it afterwards.
 */
@RunWith(AndroidJUnit4::class)
class TreeScreenTest {

    @get:org.junit.Rule val compose = androidx.compose.ui.test.junit4.createEmptyComposeRule()
    private val form = EditProfileRobot(compose)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var treeId = 0
    private var scenario: ActivityScenario<MainActivity>? = null

    private fun start(multi: Boolean = false, mode: String? = null, selected: String = "I3") {
        GeniGlue.install()
        treeId = TreeFixture.open(TreeFixture.build(multi, mode = mode), selected)
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario!!.onActivity { it.showFragment(DiagramFragment()) }
        waitFor { Global.gc != null && panelShown() || mode == "empty" }
    }

    @After
    fun tearDown() {
        // Forms opened by a test go first
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                .filterIsInstance<app.familygem.PersonEditorActivity>().forEach { it.finish() }
        }
        if (treeId != 0) GeniTrees.remove(treeId)
        scenario?.close()
        if (treeId != 0) TreeFixture.close(context, treeId)
    }

    private fun waitFor(timeoutMs: Long = 10000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(100)
        }
        throw AssertionError("timed out")
    }

    private fun panelShown(): Boolean {
        var shown = false
        scenario!!.onActivity { shown = hasDescription(it, context.getString(R.string.geni_tree_zoom_in)) }
        return shown
    }

    private fun hasDescription(activity: MainActivity, text: String): Boolean {
        val found = ArrayList<View>()
        activity.findViewById<View>(android.R.id.content).findViewsWithText(found, text, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
        return found.any { it.isShown }
    }

    private fun description(id: Int): Matcher<View> = withContentDescription(context.getString(id))

    private fun searchFor(text: String) {
        onView(description(R.string.geni_tree_search)).perform(click())
        onView(allOf(withHint(R.string.geni_tree_search), isDisplayed())).perform(replaceText(text))
    }

    private fun withHint(id: Int): Matcher<View> = androidx.test.espresso.matcher.ViewMatchers.withHint(id)

    @Test
    fun panelShowsTheSelectedPerson() {
        start()
        onView(withText("Anna Orlova")).check(matches(isDisplayed()))
        onView(withText(containsString("3 children"))).check(matches(isDisplayed()))
        onView(withText(R.string.geni_tree_panel_profile)).check(matches(isDisplayed()))
    }

    @Test
    fun searchSelectsAPersonBeyondTheCards() {
        start()
        searchFor("sidor") // Nobody of that name yet: the dialog shows the empty state
        onView(withText(R.string.geni_tree_search_none)).check(matches(isDisplayed()))
        onView(allOf(withHint(R.string.geni_tree_search), isDisplayed())).perform(replaceText("serg"))
        onView(withText(containsString("Sergei Petrov"))).perform(click())
        waitFor { Global.indi == "I7" }
        onView(allOf(withText("Sergei Petrov"), isDisplayed())).check(matches(isDisplayed()))
    }

    @Test
    fun searchAsksForTheParentFamilyAndTheBadgeFollowsIt() {
        start(multi = true)
        searchFor("mary")
        onView(withText(containsString("Mary Ann Petrova"))).perform(click())
        onView(withText(R.string.which_family)).check(matches(isDisplayed()))
        onView(withText(containsString("Boris Sidorov"))).perform(click())
        waitFor { Global.indi == "I6" && Global.familyNum == 1 }
        onView(allOf(withText(R.string.foster), isDisplayed())).check(matches(isDisplayed()))
        onView(withText(R.string.adopted)).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
    }

    @Test
    fun theFamilyOnScreenDecidesTheBadge() {
        start(multi = true)
        // Mary Ann hangs from the Petrovs: adopted there, though she is a foster child in the other family
        onView(allOf(withText(R.string.adopted), isDisplayed())).check(matches(isDisplayed()))
        onView(allOf(withText(R.string.foster), isDisplayed())).check(matches(isDisplayed())) // Sergei
    }

    @Test
    fun dismissingTheSearchChangesNothing() {
        start()
        searchFor("serg")
        androidx.test.espresso.Espresso.pressBack()
        assertEquals("I3", Global.indi)
        onView(withText("Anna Orlova")).check(matches(isDisplayed()))
    }

    @Test
    fun zoomStopsAtItsLimits() {
        start()
        var scale = 0f
        fun scaleNow(): Float { scenario!!.onActivity { scale = it.findViewById<View>(R.id.diagram_box).scaleX }; return scale }
        repeat(30) { onView(description(R.string.geni_tree_zoom_in)).perform(click()) }
        assertTrue("max 5, was ${scaleNow()}", scaleNow() <= 5.001f)
        onView(description(R.string.geni_tree_zoom_in)).check(matches(not(isEnabled())))
        repeat(40) { onView(description(R.string.geni_tree_zoom_out)).perform(click()) }
        onView(description(R.string.geni_tree_zoom_out)).check(matches(not(isEnabled())))
        onView(description(R.string.geni_tree_zoom_in)).check(matches(isEnabled()))
    }

    @Test
    fun centerKeepsTheScale() {
        start()
        onView(description(R.string.geni_tree_zoom_in)).perform(click())
        var before = 0f
        scenario!!.onActivity { before = it.findViewById<View>(R.id.diagram_box).scaleX }
        onView(description(R.string.geni_tree_center)).perform(click())
        var after = 0f
        scenario!!.onActivity { after = it.findViewById<View>(R.id.diagram_box).scaleX }
        assertEquals(before, after, 0.0001f)
    }

    private fun waitForText(text: String) = waitFor {
        try { onView(allOf(withText(text), isDisplayed())).check(matches(isDisplayed())); true } catch (e: Throwable) { false }
    }

    private fun profileOnTop(): Boolean {
        var onTop = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            onTop = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).any { it is app.familygem.profile.ProfileActivity }
        }
        return onTop
    }

    @Test
    fun profileButtonOpensTheSelectedPerson() {
        start()
        tapCard("I4")
        waitFor { Global.indi == "I4" }
        waitForText("Nikolai Petrov")
        onView(withText(R.string.geni_tree_panel_profile)).perform(click())
        waitFor { profileOnTop() }
        compose.waitUntil(10000) { compose.onAllNodesWithText("Nikolai Petrov", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        androidx.test.espresso.Espresso.pressBack()
        waitFor { !profileOnTop() && panelShown() }
        assertEquals("I4", Global.indi)
    }

    @Test
    fun emptyTreeKeepsTheAddFirstPersonFlow() {
        start(mode = "empty")
        // The balloon appears a second after the tree is read
        waitFor(12000) {
            try { onView(withText(R.string.new_person)).check(matches(isDisplayed())); true } catch (e: Throwable) { false }
        }
        onView(description(R.string.geni_tree_zoom_in)).check(matches(not(isDisplayed()))) // Hidden: nothing to zoom
        onView(description(R.string.geni_tree_search)).check(matches(not(isDisplayed())))
    }

    @Test
    fun onePersonTreeStillHasProfile() {
        start(mode = "one")
        onView(withText(R.string.geni_tree_panel_profile)).check(matches(isDisplayed()))
        onView(withText(containsString("children"))).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
        onView(withText(containsString("child"))).check(androidx.test.espresso.assertion.ViewAssertions.doesNotExist())
    }

    /** The Edit profile form on top, for [personId]. */
    private fun editorOpenFor(personId: String): Boolean {
        var shown = false
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            shown = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                .any { it is app.familygem.PersonEditorActivity && it.intent.getStringExtra(app.familygem.constant.Extra.PERSON_ID) == personId }
        }
        return shown
    }

    /** Taps the card of [personId] (its view ID is the number of the GEDCOM ID), wherever the diagram has scrolled or scaled it. */
    private fun tapCard(personId: String) {
        scenario!!.onActivity { it.findViewById<View>(app.familygem.U.extractNum(personId)).performClick() }
    }

    private fun selectionHolds(personId: String, name: String) {
        waitFor { Global.indi == personId && panelShown() }
        waitForText(name)
        var selected = false
        scenario!!.onActivity { selected = it.findViewById<View>(app.familygem.U.extractNum(personId)) != null }
        assertTrue(selected)
        assertTrue(!editorOpenFor(personId))
    }

    private fun tapSelectsNikolai() {
        tapCard("I4")
        selectionHolds("I4", "Nikolai Petrov")
        tapCard("I4") // Again: stays
        Thread.sleep(500)
        selectionHolds("I4", "Nikolai Petrov")
    }

    @Test
    fun tappingACardSelectsThePersonOnALocalTree() {
        start()
        tapSelectsNikolai()
    }

    @Test
    fun tappingACardSelectsThePersonOnAGeniTree() {
        start()
        GeniTrees.add(treeId)
        tapSelectsNikolai()
    }

    @Test
    fun tappingACardWithManyParentFamiliesAsksWhich() {
        start(multi = true)
        tapCard("I6")
        onView(withText(R.string.which_family)).check(matches(isDisplayed()))
        InstrumentationRegistry.getInstrumentation().uiAutomation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK) // Dismiss
        Thread.sleep(500)
        assertEquals("I3", Global.indi)
        tapCard("I6")
        onView(withText(containsString("Boris Sidorov"))).perform(click())
        waitFor { Global.indi == "I6" && Global.familyNum == 1 }
        onView(allOf(withText(R.string.foster), isDisplayed())).check(matches(isDisplayed()))
    }

    /** Selects [personId], then Profile and Edit. */
    private fun editFromProfile(personId: String) {
        tapCard(personId)
        waitFor { Global.indi == personId }
        waitForText(if (personId == "I4") "Nikolai Petrov" else personId)
        onView(withText(R.string.geni_tree_panel_profile)).perform(click())
        waitFor { profileOnTop() }
        val label = context.getString(app.familygem.geni.R.string.geni_profile_edit)
        compose.waitUntil(10000) { compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText(label, useUnmergedTree = true)[0].performClick()
        waitFor { editorOpenFor(personId) }
        form.waitFor("field:first")
    }

    @Test
    fun aLocalSaveKeepsTheEditAndQueuesNothingForGeni() {
        start()
        editFromProfile("I4")
        form.type("field:middle", "Ilyich")
        form.action() // Save
        waitFor { !editorOpenFor("I4") }
        assertEquals("Nikolai Ilyich /Petrov/", Global.gc.getPerson("I4").names[0].value)
        assertEquals("1948", Global.gc.getPerson("I4").eventsFacts.first { it.tag == "BIRT" }.date) // Untouched data stays as written
        val json = com.google.gson.Gson().toJson(Global.gc.getPerson("I4"))
        assertTrue(json, !json.contains("_GENI"))
        assertTrue(kotlinx.coroutines.runBlocking { Geni.store(context).jobs(treeId) }.isEmpty())
    }

    @Test
    fun aGeniTreeProfileEditOffersThePrivacyForm() {
        start()
        GeniTrees.add(treeId)
        editFromProfile("I4")
        compose.onNodeWithText(context.getString(app.familygem.geni.R.string.geni_edit_privacy)).performScrollTo().assertExists()
        form.back()
        waitFor { !editorOpenFor("I4") }
    }
}
