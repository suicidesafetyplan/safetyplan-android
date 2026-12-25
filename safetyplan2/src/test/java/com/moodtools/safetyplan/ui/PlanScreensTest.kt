package com.moodtools.safetyplan.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.DraftLine
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.theme.SafetyPlanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Plan tab and the editors as someone uses them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@OptIn(ExperimentalTestApi::class)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
class PlanScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = compose.activity
    private val graph get() = context.graph
    private val plan get() = graph.plan.state.value.plan

    private lateinit var inputMode: InputModeManager

    private fun show(import: LegacyImport = LegacyImport.NothingToDo, vararg items: PlanItem) {
        runBlocking {
            graph.launch()
            if (items.isNotEmpty()) graph.plan.add(items.toList())
        }
        compose.setContent { inputMode = LocalInputModeManager.current; SafetyPlanTheme { AppShell(Launch(import, showsSetup = false)) } }
        compose.waitForIdle()
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(matcher)
    }

    private fun until(condition: () -> Boolean) = compose.waitUntil(5_000, condition)

    @Test fun `every section is a heading that opens its editor, in the plan's order`() {
        show()
        for (info in SectionTitles) {
            scrollTo(hasText(info) and isHeading() and hasClickAction())
            compose.onNode(hasText(info) and isHeading() and hasClickAction()).assertIsDisplayed()
        }
    }

    @Test fun `tapping an example adds it, and it takes the question's place`() {
        show()
        compose.onNodeWithText("Not sleeping").performClick()
        until { plan.items(PlanSection.WARNING_SIGNS).size == 1 }
        compose.waitForIdle()
        compose.onNodeWithText("Not sleeping").assertIsDisplayed()
        compose.onNodeWithText("Arguing more than usual").assertDoesNotExist()
        compose.onNodeWithText("What thoughts, images, moods, situations or behaviors tell you that a crisis may be developing?").assertDoesNotExist()
    }

    @Test fun `writing your own line and saving it`() {
        show()
        compose.onNodeWithText("Warning Signs").performClick()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithContentDescription("Item 1").performTextInput("Skipping meals")
        compose.onNodeWithText("Save").performClick()
        until { plan.items(PlanSection.WARNING_SIGNS).map { it.text } == listOf("Skipping meals") }
        compose.waitForIdle()
        compose.onNodeWithText("Cancel").assertDoesNotExist()
        compose.onNodeWithText("Skipping meals").assertIsDisplayed()
    }

    @Test fun `TalkBack can move and remove a line`() {
        show(items = arrayOf(PlanItem(PlanSection.WARNING_SIGNS, "First"), PlanItem(PlanSection.WARNING_SIGNS, "Second")))
        compose.onNodeWithText("Warning Signs").performClick()
        val actions = compose.onNodeWithContentDescription("Move First").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Move down"), actions.map { it.label })
        compose.runOnUiThread { actions.single().action() }
        compose.waitForIdle()
        val order = compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().map { it.config[SemanticsProperties.EditableText].text }
        assertEquals(listOf("Second", "First"), order)
        compose.onNodeWithContentDescription("Remove Second").performClick()
        compose.onNodeWithText("Save").performClick()
        until { plan.items(PlanSection.WARNING_SIGNS).map { it.text } == listOf("First") }
    }

    @Test fun `an unsaved draft is offered on Plan, and can be discarded`() {
        runBlocking { graph.drafts.set("coping", Draft(listOf(DraftLine("1", "Half a thou")))) }
        show()
        compose.onNodeWithText("Unsaved changes: Coping Strategies").assertIsDisplayed()
        compose.onNodeWithText("Continue editing").performClick()
        compose.onNodeWithText("Half a thou").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        until { graph.drafts.get("coping") == null }
        compose.waitForIdle()
        compose.onNodeWithText("Unsaved changes: Coping Strategies").assertDoesNotExist()
    }

    @Test fun `calling a contact opens the dialer with the number, with no question before it`() {
        context.addPhoneApps()
        show(items = arrayOf(PlanItem(PlanSection.CONTACTS, "Maya", "(555) 010-0112"), PlanItem(PlanSection.CONTACTS, "Jo")))
        scrollTo(hasContentDescription("Call Maya"))
        compose.onNodeWithContentDescription("Call Jo").assertDoesNotExist()
        compose.onNodeWithContentDescription("Call Maya").performClick()
        val sent = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL, sent.action)
        assertEquals("tel:5550100112", sent.dataString)
    }

    @Test fun `on a device that can't call, the number is shown to copy`() {
        show(items = arrayOf(PlanItem(PlanSection.CONTACTS, "Maya", "555-0112")))
        scrollTo(hasContentDescription("Call Maya"))
        compose.onNodeWithContentDescription("Call Maya").performClick()
        compose.onNodeWithText("This device can’t make calls. Call the number from another phone.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Copy number").assertIsDisplayed()
    }

    @Test fun `an old plan that couldn't be saved is still shown`() {
        val readable = Plan(listOf(PlanItem(PlanSection.PLACES, "The old library")))
        show(LegacyImport.Incomplete(readable, isSaved = false))
        compose.onNodeWithText("Part of your earlier plan could not be read").assertIsDisplayed()
        compose.onNodeWithText("The old library").assertIsDisplayed()
    }

    @Test fun `sharing as text hands over the whole plan`() {
        show(items = arrayOf(PlanItem(PlanSection.COPING, "Play guitar")))
        compose.onNodeWithContentDescription("Share and files").performClick()
        compose.onNodeWithText("Share as text").performClick()
        val chooser = shadowOf(compose.activity).nextStartedActivity
        val sent = checkNotNull(androidx.core.content.IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
        assertEquals("text/plain", sent.type)
        assertTrue("• Play guitar" in sent.getStringExtra(Intent.EXTRA_TEXT).orEmpty())
    }

    @Test fun `an empty plan can't be shared, but one can be imported`() {
        show()
        compose.onNodeWithContentDescription("Share and files").performClick()
        compose.onNodeWithText("Your plan is empty. Add something to it first.").assertIsDisplayed()
        for (button in listOf("Share as text", "Make a PDF", "Export file")) compose.onNodeWithText(button).assertIsNotEnabled()
        compose.onNodeWithText("Import").assertIsEnabled()
    }

    @Test fun `a plan opened from another app is offered, then imported`() {
        val uri = Uri.parse("content://mail/plan")
        shadowOf(context.contentResolver).registerInputStream(uri, PlanFile.write(Plan(listOf(PlanItem(PlanSection.COPING, "From my old phone")))).inputStream())
        runBlocking { graph.launch() }
        compose.setContent { SafetyPlanTheme { AppShell(Launch(LegacyImport.NothingToDo, showsSetup = false), uri) } }
        until { compose.onAllNodes(hasText("Import this plan?")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("The file has 1 entry.").assertIsDisplayed()
        compose.onNodeWithText("Import").performClick()
        until { plan.items(PlanSection.COPING).map { it.text } == listOf("From my old phone") }
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-xhdpi") fun `on a tablet lines stay a readable width, beside the tabs`() {
        show()
        val row = compose.onNode(hasText("Warning Signs") and isHeading()).getUnclippedBoundsInRoot()
        assertTrue(row.right - row.left < 640.dp)
        assertTrue(compose.onNodeWithText("Crisis").getUnclippedBoundsInRoot().right < row.left)
    }

    @Test @Config(fontScale = 2f) fun `at the largest text every control still fits and is big enough`() {
        show(items = arrayOf(PlanItem(PlanSection.CONTACTS, "Maya", "555-0112")))
        scrollTo(hasContentDescription("Text Maya"))
        for (label in listOf("Call Maya", "Text Maya")) {
            compose.onNodeWithContentDescription(label).assertIsDisplayed().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        scrollTo(hasText("Contacts"))
        compose.onNodeWithText("Contacts").performClick()
        for (label in listOf("Cancel", "Save")) compose.onNodeWithText(label).assertIsDisplayed()
        for (label in listOf("Remove Maya", "Move Maya")) compose.onNodeWithContentDescription(label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    private companion object {
        val SectionTitles = listOf(
            "Warning Signs", "Coping Strategies", "Reasons to Live", "Contacts", "Places for Distraction", "Making Environment Safe", "Other",
        )
    }

    @Test fun `with a real keyboard Enter goes to the next line, Tab leaves the field and nothing is typed by them`() {
        show(items = arrayOf(PlanItem(PlanSection.COPING, "Walk"), PlanItem(PlanSection.CONTACTS, "Maya", "555-0112")))
        compose.onNodeWithText("Coping Strategies").performClick()
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) } // As a phone does at the first key.
        compose.onNode(hasSetTextAction() and hasContentDescription("Item 1")).requestFocus().performKeyInput { pressKey(Key.Enter) }
        compose.onNode(hasSetTextAction() and hasContentDescription("Item 2")).assertIsFocused().performTextInput("Sing")
        compose.onNode(hasSetTextAction() and hasContentDescription("Item 2")).performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithContentDescription("Move Sing").assertIsFocused().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        compose.onNode(hasSetTextAction() and hasContentDescription("Item 2")).assertIsFocused()
        compose.onNodeWithText("Save").performClick()
        until { plan.items(PlanSection.COPING).size == 2 }
        assertEquals(listOf("Walk", "Sing"), plan.items(PlanSection.COPING).map { it.text })
        scrollTo(hasText("Contacts"))
        compose.onNodeWithText("Contacts").performClick()
        compose.onNode(hasSetTextAction() and hasText("Maya")).requestFocus().performKeyInput { pressKey(Key.Enter) }
        compose.onNode(hasSetTextAction() and hasText("555-0112")).assertIsFocused()
    }

    @Test fun `after two imports that replaced it, the person's own plan can still be brought back`() {
        show(items = arrayOf(PlanItem(PlanSection.COPING, "My own")))
        runBlocking { for (text in listOf("Wrong file", "Another file")) graph.plan.replaceWith(Plan(listOf(PlanItem(PlanSection.COPING, text)))) }
        val own = runBlocking { graph.plan.replacedPlans().last() }
        compose.onNodeWithContentDescription("Share and files").performClick()
        until { compose.onAllNodesWithText("Bring back the previous plan").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Bring back the previous plan").performScrollTo().performClick()
        compose.onAllNodes(hasClickAction() and hasText(java.time.Year.now().toString(), substring = true))[1].performClick()
        until { plan.sameContent(own.plan) }
        assertEquals("My own", plan.items.single().text)
    }
}
