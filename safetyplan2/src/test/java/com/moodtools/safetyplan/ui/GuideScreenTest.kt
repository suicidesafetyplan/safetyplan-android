package com.moodtools.safetyplan.ui

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.guide.Block
import com.moodtools.safetyplan.ui.guide.Guide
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
class GuideScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = compose.activity

    private fun show(vararg items: PlanItem) {
        context.addPhoneApps()
        context.addApp("Browser", Intent.ACTION_VIEW, "https")
        runBlocking {
            context.graph.launch()
            if (items.isNotEmpty()) context.graph.plan.add(items.toList())
        }
        compose.setContent { SafetyPlanTheme { AppShell(Launch(LegacyImport.NothingToDo, showsSetup = false)) } }
        compose.onNodeWithText("Guide").performClick()
        compose.waitForIdle()
    }

    private fun nextUrl() = shadowOf(compose.activity).nextStartedActivity?.dataString

    @Test fun `every page is listed and opens, and Back returns`() {
        show()
        val articles = Guide.load(context.resources)
        assertEquals(listOf("overview", "coping", "recovering", "safetyPlan", "suicidePrevention", "environment", "resources"), articles.map { it.id })
        for (article in articles) {
            compose.onNodeWithText(article.title).performScrollTo().performClick()
            compose.waitForIdle()
            compose.onNode(hasText(article.headline) and isHeading()).assertIsDisplayed()
            for (block in article.blocks) if (block is Block.Heading) compose.onNode(hasText(block.text) and isHeading()).performScrollTo().assertIsDisplayed()
            compose.onNodeWithContentDescription("Back").performClick()
            compose.waitForIdle()
        }
        assertTrue(compose.onAllNodes(hasText("Privacy policy")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun `the privacy policy and the version are at the end of Instructions`() {
        show()
        compose.onNodeWithText("Plan").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Instructions").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Privacy policy").performScrollTo().performClick()
        assertEquals("https://suicidesafetyplan.app/privacy.html", nextUrl())
        compose.onNodeWithText("Version 2.0.0").performScrollTo().assertIsDisplayed()
    }

    @Test fun `a page shows the person's own lines, and nothing for an empty section`() {
        show(PlanItem(PlanSection.REASONS_TO_LIVE, "Biscuit, my dog"), PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"))
        compose.onNodeWithText("Coping").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Biscuit, my dog").performScrollTo().assertIsDisplayed()
        assertEquals(2, compose.onAllNodes(hasText("From your plan")).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Call Maya").performScrollTo().performClick()
        assertEquals("tel:5550112", nextUrl())
    }

    @Test fun `Open Crisis goes to the tab, and Guide returns to the page`() {
        show()
        compose.onNodeWithText("Coping").performClick()
        compose.onNodeWithText("Open Crisis").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Crisis") and hasClickAction()).assertIsSelected()
        compose.onNodeWithText("Guide").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Coping with suicidal thoughts").assertIsDisplayed()
        compose.onNodeWithText("Guide").performClick() // Again: the list.
        compose.waitForIdle()
        compose.onNodeWithText("Resources").assertIsDisplayed()
    }

    @Test fun `links open in the browser`() {
        show()
        compose.onNodeWithText("Resources").performClick()
        compose.onNodeWithText("Find A Helpline", substring = true).performScrollTo().performClick()
        assertEquals("https://findahelpline.com/", nextUrl())
    }

    @Test fun `blocks this version doesn't know are left out`() {
        val json = """{"articles":[{"id":"a","title":"A","headline":"H","blocks":[{"type":"video","url":"x"},{"type":"numbered","items":["1","2"]},
            {"type":"planSection","section":"later"},{"type":"link","text":"t","url":"javascript:x"},{"type":"note","text":"n"}]}]}"""
        assertEquals(listOf(Block.Numbered(listOf("1", "2")), Block.Note("n")), Guide.parse(json).single().blocks)
    }

    @Test @Config(qualifiers = "ar-w411dp-h914dp-xxhdpi", fontScale = 2f) fun `every language has every page`() {
        val articles = Guide.load(context.resources)
        assertEquals(7, articles.size)
        assertTrue(articles.all { it.title.isNotBlank() && it.blocks.isNotEmpty() })
    }
}
