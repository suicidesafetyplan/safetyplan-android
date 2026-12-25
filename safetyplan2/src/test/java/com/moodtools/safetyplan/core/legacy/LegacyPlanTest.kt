package com.moodtools.safetyplan.core.legacy

import com.moodtools.safetyplan.core.plan.PlanSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyPlanTest {
    private val labels = LegacyLabels("Therapist", "Psychiatrist")
    private fun texts(data: LegacyData, section: PlanSection) = LegacyPlan.read(data, labels).items(section).map { it.text }
    private fun contacts(data: LegacyData) = LegacyPlan.read(data, labels).items(PlanSection.CONTACTS).map { it.text to it.phone }

    @Test fun `every slot of every list, in order`() {
        val saved = listOf("WARNINGSIGN", "COPINGSTRATEGY", "DISTRACTIONPLACE", "NAME", "NUMBER").flatMap { key -> (1..10).map { "$key$it" } } +
            "REASONTOLIVE" + (2..10).map { "REASONTOLIVE$it" } + "EXTRANOTE"
        val data = LegacyData(saved.associateWith { if (it.startsWith("NUMBER")) "555 01${it.removePrefix("NUMBER").padStart(2, '0')}" else "words of $it" })
        assertEquals((1..10).map { "words of WARNINGSIGN$it" }, texts(data, PlanSection.WARNING_SIGNS))
        assertEquals((1..10).map { "words of COPINGSTRATEGY$it" }, texts(data, PlanSection.COPING))
        assertEquals((1..10).map { "words of DISTRACTIONPLACE$it" }, texts(data, PlanSection.PLACES))
        assertEquals(listOf("words of REASONTOLIVE") + (2..10).map { "words of REASONTOLIVE$it" }, texts(data, PlanSection.REASONS_TO_LIVE))
        assertEquals((1..10).map { "words of NAME$it" to "555 01${"$it".padStart(2, '0')}" }, contacts(data))
        assertEquals("words of EXTRANOTE", LegacyPlan.read(data, labels).other)
        assertTrue(LegacyPlan.counts(data).values.all { it == 10 })
    }

    @Test fun `the first reason to live has no number in its key`() {
        assertEquals(listOf("My dog"), texts(LegacyData(mapOf("REASONTOLIVE" to "My dog", "REASONTOLIVE1" to "never written by the app")), PlanSection.REASONS_TO_LIVE))
    }

    @Test fun `gaps and blank slots`() {
        val data = LegacyData(mapOf("WARNINGSIGN1" to "", "WARNINGSIGN3" to "Three", "WARNINGSIGN4" to "  \n", "WARNINGSIGN9" to " Nine "))
        assertEquals(listOf("Three", "Nine"), texts(data, PlanSection.WARNING_SIGNS))
        assertEquals(2, LegacyPlan.counts(data)[PlanSection.WARNING_SIGNS])
    }

    @Test fun `contacts with no name, no number, or neither`() {
        val data = LegacyData(mapOf("NAME1" to "Sam", "NUMBER1" to "", "NAME2" to " ", "NUMBER2" to "555 0102", "NAME3" to "", "NUMBER3" to "", "NUMBER5" to "555 0105", "NAME10" to "Jo", "NUMBER10" to "555 0110 x4"))
        assertEquals(listOf("Sam" to null, "" to "555 0102", "" to "555 0105", "Jo" to "555 0110 x4"), contacts(data))
        assertEquals(4, LegacyPlan.counts(data)[PlanSection.CONTACTS])
    }

    @Test fun `the oldest contacts come after, without repeats`() {
        val data = LegacyData(
            safetyPlan = mapOf("NAME1" to "Sam", "NUMBER1" to "555 0101", "NAME2" to "Dr. Lee", "NUMBER2" to "(555) 0199"),
            friendsFamily = mapOf("FRIENDSFAMILYNUMBER1" to "Sam ", "FRIENDSFAMILYNUMBER4" to "Mum", "FRIENDSFAMILYNUMBER5" to "Mum", "FRIENDSFAMILYNUMBER10" to "Al"),
            phoneNumbers = mapOf("COUNSELORNUMBER" to "5550199", "PSYCHIATRISTNUMBER" to "555-0188"),
        )
        assertEquals(listOf("Sam" to "555 0101", "Dr. Lee" to "(555) 0199", "Mum" to null, "Al" to null, "Psychiatrist" to "555-0188"), contacts(data))
    }

    @Test fun `the same words twice are both kept`() {
        assertEquals(listOf("Walk", "Walk"), texts(LegacyData(mapOf("COPINGSTRATEGY1" to "Walk", "COPINGSTRATEGY2" to "Walk")), PlanSection.COPING))
    }

    @Test fun `words are picked out of a broken file`() {
        val text = """<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map><string name="WARNINGSIGN1">Tom &amp; &quot;Jo&quot; &#128522;</string>
            <string name="COPINGSTRATEGY2"></string><string name="EXTRANOTE">Cut off he"""
        val found = LegacySalvage.strings(text)
        assertEquals("Tom & \"Jo\" \uD83D\uDE0A", found["WARNINGSIGN1"])
        assertEquals("", found["COPINGSTRATEGY2"])
        assertEquals("Cut off he", found["EXTRANOTE"])
    }
}
