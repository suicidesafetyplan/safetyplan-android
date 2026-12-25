package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.Fixtures
import com.moodtools.safetyplan.core.list
import com.moodtools.safetyplan.core.text
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PlanFileTest {
    private fun JsonElement.items() = list("items").map { Triple(it.text("section"), it.text("text").orEmpty(), it.text("phone")) }
    private fun Plan.lines() = items.map { Triple(it.section.id, it.text, it.phone) }

    @Test fun `every shared plan file`() {
        val files = Fixtures.json("plans/index.json").list("files")
        assertTrue(files.size >= 31)
        for (case in files) {
            val name = case.text("file")!!
            val reading = PlanFile.read(Fixtures.bytes("plans/$name"))
            if (case.text("valid") == "true") {
                val plan = (reading as? PlanFile.Reading.Valid)?.plan ?: throw AssertionError("$name was refused: $reading")
                assertEquals(name, case.items(), plan.lines())
                assertEquals(name, case.text("other").orEmpty(), plan.other)
                assertEquals("$name ids", plan.items.size, plan.items.map { it.id }.distinct().size)
                assertTrue("$name ids", plan.items.all { ID.matches(it.id) })
                // And written again, nothing is lost.
                assertEquals(name, plan, (PlanFile.read(PlanFile.write(plan)) as PlanFile.Reading.Valid).plan)
            } else {
                val reason = when (reading) {
                    PlanFile.Reading.Damaged -> "damaged"
                    PlanFile.Reading.NotAPlan -> "notAPlan"
                    PlanFile.Reading.NewerVersion -> "newerVersion"
                    is PlanFile.Reading.Valid -> "nothing: it was read"
                }
                assertEquals(name, case.text("reason"), reason)
            }
        }
    }

    @Test fun `the exact shape`() {
        val plan = Plan(
            listOf(
                PlanItem(PlanSection.WARNING_SIGNS, "Not sleeping", id = "6F0C2B1E-3B7A-4F0B-9C55-0E4F6B7A1D21"),
                PlanItem(PlanSection.CONTACTS, "Sam", "555 010 0123", "A1D7E8C4-52C9-4C1E-8B0E-7F2D9B3C6E10"),
                PlanItem(PlanSection.CONTACTS, "", "555 010 0124", "A1D7E8C4-52C9-4C1E-8B0E-7F2D9B3C6E11"),
            ),
            "Free text",
            Instant.parse("2026-12-24T17:00:00.123Z"),
        )
        val expected = """
            { "format": "safetyplan", "version": 1, "updated": "2026-12-24T17:00:00Z",
              "items": [
                { "id": "6F0C2B1E-3B7A-4F0B-9C55-0E4F6B7A1D21", "section": "warningSigns", "text": "Not sleeping" },
                { "id": "A1D7E8C4-52C9-4C1E-8B0E-7F2D9B3C6E10", "section": "contacts", "text": "Sam", "phone": "555 010 0123" },
                { "id": "A1D7E8C4-52C9-4C1E-8B0E-7F2D9B3C6E11", "section": "contacts", "text": "", "phone": "555 010 0124" }
              ],
              "other": "Free text" }"""
        assertEquals(Json.parseToJsonElement(expected), Json.parseToJsonElement(PlanFile.write(plan).toString(Charsets.UTF_8)))
    }

    @Test fun `half an emoji is kept as a mark, and reads back the same`() {
        val plan = Plan(listOf(PlanItem(PlanSection.COPING, "a\uD83Db \uD83D\uDE0A"))).cleaned()
        assertEquals("a\uFFFDb \uD83D\uDE0A", plan.items[0].text)
        assertEquals(plan.items, (PlanFile.read(PlanFile.write(plan)) as PlanFile.Reading.Valid).plan.items)
    }

    @Test fun `thousands of nested brackets and a huge file are refused`() {
        assertEquals(PlanFile.Reading.Damaged, PlanFile.read("[".repeat(200_000).toByteArray()))
        assertEquals(PlanFile.Reading.NotAPlan, PlanFile.read(ByteArray(PlanFile.MAX_BYTES + 1)))
    }

    private companion object {
        val ID = Regex("[0-9A-F]{8}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{12}")
    }
}
