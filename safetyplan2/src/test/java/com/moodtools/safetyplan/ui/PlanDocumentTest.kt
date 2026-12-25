package com.moodtools.safetyplan.ui

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.moodtools.safetyplan.core.crisis.CountrySources
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.share.Paper
import com.moodtools.safetyplan.ui.share.PlanDocument
import com.moodtools.safetyplan.ui.share.PlanPdf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.Locale

/** What the shared text and the PDF say. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PlanDocumentTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private val plan = Plan(
        listOf(
            PlanItem(PlanSection.WARNING_SIGNS, "Not sleeping"),
            PlanItem(PlanSection.CONTACTS, "Maya", "+44 20 7946 0100"),
            PlanItem(PlanSection.CONTACTS, "", "555-0147"),
            PlanItem(PlanSection.CONTACTS, "Jo"),
        ),
        other = "Key is with Sam.\nCat food in the hall.",
        updated = Instant.parse("2026-12-24T17:00:00Z"),
    )

    private fun document(country: String?, language: String = "en", plan: Plan = this.plan): PlanDocument {
        val localized = context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) })
        val nowhere = object : CountrySources {
            override fun regions() = emptyList<String>()
            override fun languages() = listOf(language)
        }
        return PlanDocument.of(localized, plan, CrisisResolver.resolve(context.graph.crisis.data.value, country, nowhere))
    }

    @Test fun `the text holds every section in order, then the country's numbers`() {
        assertEquals(
            """
            Safety Plan
            Updated December 24, 2026

            Warning Signs
            • Not sleeping

            Coping Strategies
            Nothing added

            Reasons to Live
            Nothing added

            Contacts
            • Maya +44 20 7946 0100
            • 555-0147
            • Jo

            Places for Distraction
            Nothing added

            Making Environment Safe
            Nothing added

            Other
            Key is with Sam.
            Cat food in the hall.

            Crisis numbers for United States
            • Emergency number: 911
            • 988 Suicide & Crisis Lifeline: 988
            • Crisis Text Line: Text HOME to 741741
            """.trimIndent(),
            document("US").asText(),
        )
    }

    @Test fun `every country gets its own numbers, or the link, and never another's`() {
        for (entry in context.graph.crisis.data.value.entries) {
            val crisis = checkNotNull(document(entry.id).crisis)
            val text = crisis.lines.joinToString("\n")
            for (number in entry.emergency) assertTrue(entry.id, number.display in text)
            val main = entry.mainLine
            if (main == null) assertTrue(entry.id, "findahelpline.com" in text) else assertTrue(entry.id, main.name in text)
            // American Samoa and other US territories really have 988.
            if (entry.lines.none { it.name.startsWith("988") }) assertFalse(entry.id, "988 Suicide" in text)
        }
    }

    @Test fun `separate services are named, not called one emergency number`() {
        assertTrue(document("CN").crisis!!.lines.containsAll(listOf("Ambulance: 120", "Police: 110", "Fire department: 119")))
    }

    @Test fun `with no country there are no numbers`() = assertNull(document(null).crisis)

    @Test fun `numbers keep their direction beside right-to-left words, and are plain elsewhere`() {
        val arabicName = plan.copy(items = listOf(PlanItem(PlanSection.CONTACTS, "مايا", "+44 20 7946 0100")))
        assertTrue("\u2066+44 20 7946 0100\u2069" in document("GB", plan = arabicName).asText())
        assertTrue("\u2066+44 20 7946 0100\u2069" in document("EG", "ar").asText())
        assertFalse("\u2066" in document("GB").asText())
        assertTrue("\u2068988 Suicide & Crisis Lifeline\u2069: " in document("US", "ar").asText())
        assertFalse("\u2068" in document("US").asText())
        assertTrue(document("EG", "ar").isRightToLeft)
    }

    @Test fun `the PDF grows by pages, on the paper of the country`() {
        assertEquals(1, PlanPdf(context, document("US"), Paper.Letter).pageCount)
        val long = plan.copy(items = List(200) { PlanItem(PlanSection.COPING, "Walk around the block $it") })
        assertTrue(PlanPdf(context, document("US", plan = long), Paper.A4).pageCount in 4..10)
        assertEquals(Paper.Letter, Paper.of("us"))
        assertEquals(Paper.A4, Paper.of("GB"))
        assertEquals(Paper.A4, Paper.of(null))
    }
}
