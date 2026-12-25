package com.moodtools.safetyplan.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.theme.SafetyPlanTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Crisis with the built-in hotline file, in the countries that need something special. Only intents are read; nothing is called. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-xxhdpi")
class CrisisScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = compose.activity
    private val graph get() = context.graph
    private val zone = TimeZone.getDefault()

    @Before fun here() = TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
    @After fun back() = TimeZone.setDefault(zone)

    private fun show(country: String?, vararg items: PlanItem, hasPhone: Boolean = true) {
        if (hasPhone) context.addPhoneApps()
        // Every web page and map opens.
        for (scheme in listOf("https", "geo", "mailto")) context.addApp(scheme, if (scheme == "mailto") Intent.ACTION_SENDTO else Intent.ACTION_VIEW, scheme)
        runBlocking {
            graph.launch()
            graph.settings.chooseCountry(country)
            if (items.isNotEmpty()) graph.plan.add(items.toList())
        }
        compose.setContent { SafetyPlanTheme { AppShell(Launch(LegacyImport.NothingToDo, showsSetup = false)) } }
        compose.onNodeWithText(context.getString(R.string.crisis_title)).performClick()
        compose.waitForIdle()
    }

    private fun plain(text: String) = text.filterNot { it in "\u2066\u2069" }

    /** Text as people see it, without the invisible marks around numbers. */
    private fun says(text: String) = SemanticsMatcher("says '$text'") { node ->
        val words = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        words.any { text in plain(it) }
    }

    private fun count(text: String) = compose.onAllNodes(says(text)).fetchSemanticsNodes().size
    private fun assertNone(text: String) = assertEquals(text, 0, count(text))
    private fun until(condition: () -> Boolean) = compose.waitUntil(5_000, condition)

    private fun top(id: Int) = compose.onNodeWithText(context.getString(id)).fetchSemanticsNode().positionInRoot.y

    @Test fun `own contacts come before other helplines when there is a main one`() {
        show("US", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"))
        assertTrue(top(R.string.crisis_contacts) < top(R.string.crisis_moreLines))
        assertTrue(top(R.string.crisis_moreLines) < top(R.string.crisis_goInPerson))
    }

    @Test fun `the only helplines come before own contacts when none is for everyone`() {
        show("LA", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"))
        assertTrue(top(R.string.crisis_moreLines) < top(R.string.crisis_contacts))
    }

    private fun opened(text: String): Intent {
        compose.onAllNodes(says(text) and hasClickAction()).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        return checkNotNull(shadowOf(compose.activity).nextStartedActivity) { "$text opened nothing" }
    }

    @Test fun `United States, in the brief's order, with no question before a call`() {
        show("US", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"), PlanItem(PlanSection.CONTACTS, "", "555-0147"), PlanItem(PlanSection.CONTACTS, "Jo"))
        val places = listOf("Call 911", "Call 988", "Text HOME to 741741", "Your contacts", "More helplines", "Find Urgent Care", "Find Emergency Department", "Numbers for United States", "Tell us")
        assertEquals(places, places.sortedBy { compose.onAllNodes(says(it)).fetchSemanticsNodes().first().positionInRoot.y })
        assertEquals(1, count("Emergency services"))
        assertEquals("tel:911", opened("Call 911").dataString)
        val call = opened("Call 988")
        assertEquals(Intent.ACTION_DIAL to "tel:988", call.action to call.dataString)
        val text = opened("Text HOME to 741741")
        assertEquals("smsto:741741?body=HOME", text.dataString)
        assertEquals("tel:5550112", opened("Call Maya").dataString)
        assertEquals("smsto:5550147", opened("Text 555-0147").dataString)
        assertNone("Call Jo")
        assertEquals(1, count("For veterans"))
        assertEquals("https://988lifeline.org/deaf-hard-of-hearing-hearing-loss/", opened("Open 988lifeline.org").dataString)
    }

    @Test fun `maps open for care nearby`() {
        show("US")
        assertEquals("geo:0,0?q=urgent%20care", opened("Find Urgent Care").dataString)
        assertEquals("geo:0,0?q=emergency%20department", opened("Find Emergency Department").dataString)
    }

    @Test fun `tell us says the version, the phone and the country, and nothing from the plan`() {
        show("BE-nl", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"))
        val mail = opened("Tell us")
        val body = android.net.Uri.decode(mail.dataString)
        assertTrue(body, body.startsWith("mailto:support@inquiryhealth.com") && "App version: 2.0.0" in body && "Country in the app: Belgium" in body)
        assertTrue(body, "Maya" !in body && "0112" !in body)
    }

    @Test fun `Belgium offers its other languages, and every emergency number says what it reaches`() {
        show("BE-fr")
        assertEquals("tel:112", opened("Call 112").dataString)
        assertEquals(1, count("Police"))
        assertEquals("tel:101", opened("Call 101").dataString)
        assertEquals("tel:080032123", opened("Call 0800 32 123").dataString)
        assertEquals(1, count("Numbers for Belgium (French)"))
        compose.onNode(says("Numbers for Belgium (Dutch)")).performScrollTo().performClick()
        until { graph.settings.settings.value.country == "BE-nl" }
        compose.waitForIdle()
        assertEquals(1, count("Call 1813"))
        assertEquals(1, count("Hours: Mon–Sat 16:00–22:00, Wed 14:00–22:00"))
        assertEquals(1, count("For young people"))
    }

    @Test fun `in Japan one number reaches two services`() {
        show("JP")
        assertEquals(1, count("Call 119"))
        assertEquals(1, count("Ambulance, Fire department"))
        assertEquals("tel:110", opened("Call 110").dataString)
    }

    @Test fun `Turkey has an emergency number and no line`() {
        show("TR")
        assertEquals(1, count("Call 112"))
        assertEquals(1, compose.onAllNodes(says("No crisis line listed for") and isHeading()).fetchSemanticsNodes().size)
        assertEquals("https://findahelpline.com", opened("Open findahelpline.com").dataString)
        assertNone("More helplines")
        assertNone("988")
    }

    @Test fun `North Korea has neither, and no other country's number appears`() {
        show("KP")
        assertEquals(1, count("No emergency number listed for North Korea"))
        assertEquals(1, count("No crisis line listed for North Korea"))
        for (text in listOf("911", "988", "112")) assertNone(text)
    }

    @Test fun `Laos has only a youth line, labeled and never the main one`() {
        show("LA")
        assertEquals(1, count("No crisis line listed for Laos"))
        assertEquals(1, count("For young people"))
        for ((number, service) in listOf("1195" to "Ambulance", "1191" to "Police", "1190" to "Fire department")) {
            assertEquals(1, compose.onAllNodes(says("Call $number") and says(service)).fetchSemanticsNodes().size)
        }
        assertNone("Emergency services")
        assertTrue(compose.onNode(says("More helplines")).fetchSemanticsNode().positionInRoot.y < compose.onNode(says("Lao Youth Union 1554")).fetchSemanticsNode().positionInRoot.y)
    }

    @Test fun `Chile's star number is dialed by hand`() {
        show("CL")
        assertEquals("tel:6003607777", opened("Call 600 360 7777").dataString)
        assertNone("Call *4141")
        assertEquals(1, count("Dial this number by hand. The app can’t dial it for you."))
        compose.onNode(says("Copy *4141")).performScrollTo().performClick()
        compose.waitForIdle()
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
        assertEquals("*4141", clip?.getItemAt(0)?.text.toString())
    }

    @Test fun `a device that can't call or text shows the numbers to copy`() {
        show("US", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"), hasPhone = false)
        assertEquals(1, count("This device can’t make calls."))
        assertNone("Call 911")
        assertNone("Call 988")
        compose.onNode(says("Copy 911")).performClick()
        compose.waitForIdle()
        assertNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals(1, count("Copy 741741"))
        compose.onNode(says("Text HOME to 741741")).performScrollTo().assertIsDisplayed()
    }

    @Test fun `a country the file doesn't have shows no other country's number`() {
        show("AQ")
        assertEquals(1, count("No emergency number listed for Antarctica"))
        assertNone("911")
    }

    @Test @Config(qualifiers = "en-w411dp-h914dp-xxhdpi") fun `a phone that doesn't know its country asks for one`() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        show(null)
        for (number in listOf("911", "988", "112")) assertNone(number)
        assertEquals("https://findahelpline.com", opened("Open findahelpline.com").dataString)
        compose.onAllNodes(says("Choose your country") and hasClickAction()).onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Afghanistan").performClick()
        until { graph.settings.settings.value.country == "AF" }
        compose.waitForIdle()
        assertEquals(1, count("Numbers for Afghanistan"))
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-xhdpi") fun `on a tablet everything keeps a readable width`() {
        show("US", hasPhone = false)
        for (text in listOf("988 Suicide & Crisis Lifeline", "Find Urgent Care", "Numbers for United States")) {
            val bounds = compose.onAllNodes(says(text)).fetchSemanticsNodes().first().size.width / compose.density.density
            assertTrue("$text $bounds", bounds <= 640)
        }
    }

    @Test fun `are you in Spain is asked once, and yes switches`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        show("US")
        compose.onNodeWithText("Are you in Spain?").assertIsDisplayed()
        compose.onNodeWithText("Your time zone matches Spain. The numbers here are for United States.").assertIsDisplayed()
        compose.onNodeWithText("Yes, use numbers for Spain").performClick()
        until { graph.settings.settings.value.country == "ES" }
        compose.waitForIdle()
        assertNone("Are you in Spain?")
        assertEquals(1, count("Call 024"))
    }

    @Test fun `no to Spain keeps the country and isn't asked again`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        show("US")
        compose.onNodeWithText("No, keep United States").performClick()
        until { graph.settings.settings.value.askedCountries == setOf("ES") }
        compose.waitForIdle()
        assertNone("Are you in Spain?")
        assertEquals(1, count("Call 911"))
    }

    @Test fun `changing the country by searching`() {
        show("US")
        compose.onNode(says("Numbers for United States")).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("United States").assertIsSelected()
        compose.onNode(hasSetTextAction()).performTextInput("cote d'iv")
        compose.onNodeWithText("Côte d’Ivoire").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("zzz")
        compose.onNodeWithText("No country found").assertIsDisplayed()
        compose.onNode(hasSetTextAction()).performTextReplacement("uk")
        val found = compose.onAllNodes(hasClickAction() and !hasSetTextAction() and !hasContentDescription("Back")).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].single().text }
        assertEquals("United Kingdom", found.first())
        compose.onNodeWithText("United Kingdom").performClick()
        until { graph.settings.settings.value.country == "GB" }
        compose.waitForIdle()
        assertEquals(1, count("Numbers for United Kingdom"))
    }

    @Test @Config(fontScale = 2f) fun `at the largest text everything is reachable and big enough`() {
        show("US", PlanItem(PlanSection.CONTACTS, "Maya", "555-0112"))
        for (text in listOf("Call 911", "Call 988", "Text HOME to 741741", "Call Maya", "Find Urgent Care", "Numbers for United States", "Tell us")) {
            compose.onAllNodes(says(text) and hasClickAction()).onFirst().performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        }
    }

    @Test @Config(qualifiers = "ar-w411dp-h914dp-xxhdpi") fun `in Arabic numbers keep their order and days are translated`() {
        show("BE-nl")
        val hours = compose.onAllNodes(says("16:00–22:00")).fetchSemanticsNodes().first().config[SemanticsProperties.Text].joinToString { it.text }
        assertTrue(hours, "\u206616:00–22:00\u2069" in hours && "Mon" !in hours)
        val call = compose.onAllNodes(says("1813") and hasClickAction()).fetchSemanticsNodes().first().config[SemanticsProperties.Text].single().text
        assertTrue(call, "\u20661813\u2069" in call)
    }
}
