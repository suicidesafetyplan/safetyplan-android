package com.moodtools.safetyplan.ui

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.Place
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.settings.SetupStatus
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.plan.SectionInfo
import com.moodtools.safetyplan.ui.setup.SetupDrafts
import com.moodtools.safetyplan.ui.theme.SafetyPlanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Setting up a plan as a new person does. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
class SetupScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = compose.activity
    private val graph get() = context.graph
    private val plan get() = graph.plan.state.value.plan
    private val settings get() = graph.settings.settings.value

    private var file by mutableStateOf<Uri?>(null)
    private var place by mutableStateOf<Place?>(null)

    private fun show(launch: Launch = Launch(LegacyImport.NothingToDo, showsSetup = true)) {
        runBlocking { graph.launch() }
        compose.setContent { SafetyPlanTheme { AppShell(launch, file, { file = null }, place, { place = null }) } }
        compose.waitForIdle()
    }

    private fun until(condition: () -> Boolean) {
        compose.waitUntil(5_000, condition)
        compose.waitForIdle()
    }

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitForStep(number: Int) = until { compose.onAllNodes(hasContentDescription("Step $number of 7")).fetchSemanticsNodes().isNotEmpty() }
    private fun field() = compose.onNode(hasSetTextAction() and hasContentDescription("Write your own"))

    @Test fun `all seven steps, from the first screen to the plan`() {
        show()
        for (text in listOf("Safety Plan", "Your plan is private and stays on this phone. No account needed.", "Get help now", "Skip for now", "Import a plan")) compose.onNodeWithText(text).assertIsDisplayed()
        tap("Set up my plan")
        for ((index, info) in SectionInfo.entries.withIndex()) {
            waitForStep(index + 1)
            compose.onNode(hasText(context.getString(info.title)) and isHeading()).assertIsDisplayed()
            assertTrue(!shows("Get help now") && !shows("Skip"))
            compose.onNodeWithContentDescription("Back").assertIsDisplayed()
            when (info) {
                SectionInfo.WARNING_SIGNS -> {
                    tap("Not sleeping")
                    until { plan.items(PlanSection.WARNING_SIGNS).size == 1 }
                    tap("Next")
                }
                SectionInfo.COPING -> { // Typed and never added: Next keeps it.
                    field().performTextInput("Play guitar")
                    compose.waitForIdle()
                    compose.onNodeWithText("Add").assertIsDisplayed()
                    tap("Next")
                }
                SectionInfo.CONTACTS -> {
                    compose.onNode(hasSetTextAction() and hasText("Name")).performTextInput("Maya")
                    compose.onNode(hasSetTextAction() and hasText("Number")).performTextInput("555-0112")
                    tap("Add")
                    until { plan.items(PlanSection.CONTACTS).size == 1 }
                    tap("Next")
                }
                SectionInfo.OTHER -> {
                    field().performTextInput("Spare key is with Jordan.")
                    tap("Next")
                }
                else -> tap("Next")
            }
        }
        until { shows("Your plan is saved") }
        until { settings.setup == SetupStatus.DONE }
        assertEquals("Not sleeping", plan.items(PlanSection.WARNING_SIGNS).single().text)
        assertEquals("Play guitar", plan.items(PlanSection.COPING).single().text)
        assertEquals("Maya" to "555-0112", plan.items(PlanSection.CONTACTS).single().let { it.text to it.phone })
        assertEquals("Spare key is with Jordan.", plan.other)
        tap("Open my plan")
        compose.onNodeWithText("Play guitar").assertIsDisplayed()
        assertTrue(!shows("Finish setting up"))
    }

    @Test fun `skip for now, then Set up my plan from the row, then finish later`() {
        show()
        tap("Skip for now")
        until { settings.setup == SetupStatus.SKIPPED && shows("Set up my plan") }
        tap("Set up my plan")
        waitForStep(1)
        tap("Next")
        waitForStep(2)
        field().performTextInput("Half a thou")
        compose.onNodeWithContentDescription("Leave setup. What you entered is kept").performClick()
        until { plan.items(PlanSection.COPING).map { it.text } == listOf("Half a thou") && shows("Finish setting up") }
        until { graph.drafts.drafts.value.isEmpty() }
        tap("Finish setting up")
        waitForStep(2)
        compose.onNodeWithText("Half a thou").assertIsDisplayed()
        compose.onNodeWithContentDescription("Leave setup. What you entered is kept").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Remove this row for good").performClick()
        until { settings.setup == SetupStatus.DONE && !shows("Finish setting up") }
    }

    @Test fun `get help now and a shortcut open Crisis and return to the same step with the words still there`() {
        show()
        tap("Get help now")
        compose.onNodeWithText("Emergency services").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to setup").performClick()
        compose.waitForIdle()
        tap("Set up my plan")
        waitForStep(1)
        tap("Next")
        waitForStep(2)
        field().performTextInput("Unfinished")
        // From the app icon: the steps have no button for it.
        place = Place.CRISIS
        compose.waitForIdle()
        compose.onNodeWithText("Emergency services").assertIsDisplayed()
        assertTrue(!shows("Your contacts"))
        compose.onNodeWithContentDescription("Back to setup").performClick()
        waitForStep(2)
        compose.onNodeWithText("Unfinished").assertIsDisplayed()
    }

    @Test fun `what was typed when the app closed is kept, once`() {
        val key = SetupDrafts.key(SectionInfo.COPING)
        runBlocking {
            graph.drafts.set(key, Draft(typedText = "Walk the d"))
            graph.drafts.set(SetupDrafts.key(SectionInfo.OTHER), Draft(typedText = "Key under the"))
            graph.launch()
            assertEquals("Walk the d", plan.items(PlanSection.COPING).single().text)
            assertEquals("Key under the", plan.other)
            assertTrue(graph.drafts.drafts.value.isEmpty())
            // Closed again after saving and before forgetting the draft.
            graph.drafts.set(key, Draft(typedText = "Walk the d"))
            SetupDrafts.addToPlan(graph.plan, graph.drafts)
        }
        assertEquals(1, plan.items(PlanSection.COPING).size)
    }

    @Test fun `typing is kept as a draft at once`() {
        show()
        tap("Set up my plan")
        waitForStep(1)
        field().performTextInput("Pacing at ni")
        until { graph.drafts.get(SetupDrafts.key(SectionInfo.WARNING_SIGNS))?.typedText == "Pacing at ni" }
        field().performImeAction()
        until { plan.items(PlanSection.WARNING_SIGNS).size == 1 && graph.drafts.drafts.value.isEmpty() }
        assertEquals(SetupStatus.IN_PROGRESS, settings.setup)
    }

    @Test fun `add puts the entry in the plan and stays on the step, and the arrow goes back`() {
        show()
        tap("Set up my plan")
        waitForStep(1)
        tap("Next")
        waitForStep(2)
        for (words in listOf("Call Sam", "Take a walk")) {
            field().performTextInput(words)
            compose.waitForIdle()
            assertTrue("Add is under the field", compose.onNodeWithText("Add").getBoundsInRoot().top >= field().getBoundsInRoot().bottom)
            tap("Add")
            until { plan.items(PlanSection.COPING).lastOrNull()?.text == words && !shows("Add") }
        }
        waitForStep(2)
        compose.onNodeWithContentDescription("Back").performClick()
        waitForStep(1)
    }

    @Test fun `system Back goes a step back`() {
        show()
        tap("Set up my plan")
        waitForStep(1)
        tap("Next")
        waitForStep(2)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        waitForStep(1)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        until { shows("Skip for now") }
    }

    @Test fun `importing a plan on the first screen ends setup`() {
        show()
        val uri = Uri.parse("content://files/plan")
        shadowOf(context.contentResolver).registerInputStream(uri, PlanFile.write(Plan(listOf(PlanItem(PlanSection.COPING, "From my old phone")))).inputStream())
        file = uri
        until { shows("Import this plan?") }
        tap("Import")
        until { shows("From my old phone") && settings.setup == SetupStatus.DONE }
        assertTrue(!shows("Skip for now"))
        assertTrue(!shows("Finish setting up"))
    }

    @Test fun `never for someone whose old plan could not be read`() {
        show(Launch(LegacyImport.Incomplete(Plan(), isSaved = true), showsSetup = false))
        assertTrue(!shows("Skip for now") && !shows("Set up my plan") && !shows("Finish setting up"))
        compose.onNodeWithText("Part of your earlier plan could not be read").assertIsDisplayed()
    }

    @Test fun `a shortcut to Crisis works over setup, over an editor and from Plan`() {
        show()
        place = Place.CRISIS
        compose.waitForIdle()
        compose.onNodeWithText("Emergency services").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to setup").performClick()
        compose.waitForIdle()
        tap("Skip for now")
        place = Place.CRISIS
        compose.waitForIdle()
        compose.onNodeWithText("Emergency services").assertIsDisplayed()
        place = Place.PLAN
        compose.waitForIdle()
        tap("Warning Signs")
        compose.onNodeWithContentDescription("Item 1").performTextInput("Skipping")
        place = Place.CRISIS
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Skipping").assertIsDisplayed()
        assertNull(shadowOf(compose.activity).nextStartedActivity)
    }

    @Test @Config(fontScale = 2f) fun `at the largest text help is first and every button can be reached`() {
        show()
        compose.onNodeWithText("Get help now").assertIsDisplayed()
        for (text in listOf("Set up my plan", "Skip for now", "Import a plan")) compose.onNodeWithText(text).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        tap("Set up my plan")
        waitForStep(1)
        compose.onNode(hasText("Next") and hasClickAction()).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Being alone for days").performScrollTo().assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w914dp-h411dp-land-xxhdpi", fontScale = 2f) fun `on its side everything scrolls`() {
        show()
        compose.onNodeWithText("Set up my plan").performScrollTo().performClick()
        waitForStep(1)
        compose.onNodeWithText("Next").performScrollTo().assertIsDisplayed()
    }
}
