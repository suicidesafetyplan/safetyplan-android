package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.Fixtures
import com.moodtools.safetyplan.core.at
import com.moodtools.safetyplan.core.list
import com.moodtools.safetyplan.core.string
import com.moodtools.safetyplan.core.text
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanMergeTest {
    private fun JsonElement.items(key: String): List<PlanItem> = (at(key) as? JsonArray).orEmpty().map { item ->
        val parts = (item as JsonArray).map { it.string() }
        PlanItem(PlanSection.of(parts[0]!!)!!, parts[1].orEmpty(), parts.getOrNull(2))
    }

    private fun List<PlanItem>.lines() = map { Triple(it.section, it.text, it.phone) }

    @Test fun `every shared merge case`() {
        val cases = Fixtures.json("plans/index.json").list("merge")
        assertTrue(cases.size >= 15)
        for (case in cases) {
            val existing = Plan(case.items("existing"), case.text("existingOther").orEmpty())
            val incoming = Plan(case.items("incoming"), case.text("incomingOther").orEmpty())
            val merged = PlanMerge.add(existing, incoming)
            assertEquals(case.text("note"), case.items("items").lines(), merged.plan.items.lines())
            assertEquals(case.text("note"), case.text("other").orEmpty(), merged.plan.other)
            // A second time adds nothing.
            assertEquals(case.text("note"), 0, PlanMerge.add(merged.plan, incoming).added)
        }
    }

    @Test fun `an id already used gets a new one`() {
        val one = PlanItem(PlanSection.COPING, "Music")
        val merged = PlanMerge.add(Plan(listOf(one)), Plan(listOf(one.copy(text = "Walk")))).plan
        assertEquals(listOf("Music", "Walk"), merged.items.map { it.text })
        assertEquals(2, merged.items.map { it.id }.distinct().size)
    }
}
