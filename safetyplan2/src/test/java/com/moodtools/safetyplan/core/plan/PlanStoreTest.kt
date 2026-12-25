package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.TestFiles
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant

class PlanStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "plan") }
    private val files = TestFiles()
    private var time = Instant.parse("2026-12-24T17:00:00Z")

    private fun store() = PlanStore(folder, files, now = { time.also { time = time.plusSeconds(1) } })
    private fun coping(text: String) = PlanItem(PlanSection.COPING, text)
    private fun Plan.texts(section: PlanSection = PlanSection.COPING) = items(section).map { it.text }
    private fun file(name: String) = File(folder, name)

    @Test fun `a new person has an empty plan and no file`() = runBlocking {
        assertEquals(PlanState(isLoaded = true), store().load())
        assertFalse(file("plan.json").exists())
    }

    @Test fun `add, edit, reorder, delete, undo and other are all on the disk`() = runBlocking {
        val store = store()
        val lines = listOf("A", "B", "C").map(::coping)
        store.add(lines)
        store.add(PlanItem(PlanSection.CONTACTS, " Sam ", " 555 0100 "))
        store.setOther("Notes")
        store.edit(lines[1].copy(text = "B2"))
        store.reorder(PlanSection.COPING, listOf(lines[2].id, lines[0].id))
        assertEquals(listOf("C", "A", "B2"), store().load().plan.texts())
        store.delete(lines[0].id)
        assertEquals(listOf("C", "B2"), store().load().plan.texts())
        store.insert(lines[0], 1)
        val again = store().load().plan
        assertEquals(listOf("C", "A", "B2"), again.texts())
        assertEquals("Sam" to "555 0100", again.items(PlanSection.CONTACTS).single().let { it.text to it.phone })
        assertEquals("Notes", again.other)
        assertEquals(store.state.value.plan, again)
    }

    @Test fun `deleting the last line of a section is saved`() = runBlocking {
        val store = store()
        val only = coping("Only")
        store.add(only)
        store.delete(only.id)
        assertTrue(store().load().plan.isEmpty)
        store.add(coping("Again"))
        store.setSection(PlanSection.COPING, emptyList())
        assertTrue(store().load().plan.isEmpty)
    }

    @Test fun `an editor's save replaces its section only, and drops blank lines`() = runBlocking {
        val store = store()
        store.add(PlanItem(PlanSection.PLACES, "Park"))
        store.setSection(PlanSection.COPING, listOf(coping("One"), coping("  "), coping("Two")))
        assertEquals(listOf("One", "Two"), store().load().plan.texts())
        assertEquals(listOf("Park"), store().load().plan.texts(PlanSection.PLACES))
    }

    @Test fun `no limit on lines or length`() = runBlocking {
        val note = "Long note \uD83D\uDE0A\n".repeat(20_000)
        val store = store()
        store.add(List(500) { coping("Line $it \uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67") })
        store.setOther(note)
        val plan = store().load().plan
        assertEquals(500, plan.items.size)
        assertEquals(note, plan.other)
    }

    @Test fun `a damaged file falls back to the backup and is kept`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        store.add(coping("Two"))
        file("plan.json").writeBytes(ByteArray(300))
        val state = store().load()
        assertEquals(listOf("One"), state.plan.texts())
        assertTrue(state.problem is PlanProblem.BackupUsed)
        assertEquals(300, file("damaged").listFiles()!!.single().length())
        // The recovered plan is the plan from now on.
        val next = store()
        assertNull(next.load().problem)
        next.add(coping("Three"))
        assertEquals(listOf("One", "Three"), store().load().plan.texts())
    }

    @Test fun `a missing file falls back to the backup`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        store.add(coping("Two"))
        file("plan.json").delete()
        assertEquals(listOf("One"), store().load().plan.texts())
    }

    @Test fun `a damaged backup is not used, and is kept when the next one is made`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        store.add(coping("Two"))
        file("plan-backup.json").writeText("junk")
        val next = store()
        assertNull(next.load().problem)
        next.add(coping("Three"))
        assertEquals(listOf("One", "Two", "Three"), store().load().plan.texts())
        file("plan.json").delete()
        assertEquals(listOf("One", "Two"), store().load().plan.texts())
    }

    @Test fun `both damaged says so, deletes nothing, and still takes new lines`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        store.add(coping("Two"))
        file("plan.json").writeText("junk one")
        file("plan-backup.json").writeText("junk two")
        val next = store()
        assertEquals(PlanProblem.Unreadable, next.load().problem)
        assertEquals("junk one", file("plan.json").readText())
        assertTrue(next.add(coping("New")).isSaved)
        assertEquals(setOf("junk one", "junk two"), file("damaged").listFiles()!!.map { it.readText() }.toSet())
        assertEquals(listOf("New"), store().load().plan.texts())
    }

    @Test fun `a full disk changes nothing, says so, and works again later`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        for (name in listOf("*", "plan.json", "plan-backup.json")) {
            files.full = setOf(name)
            assertFalse(store.add(coping("Two")).isSaved)
            assertEquals(listOf("One"), store.state.value.plan.texts())
            assertEquals(listOf("One"), store().load().plan.texts())
        }
        files.full = emptySet()
        assertTrue(store.add(coping("Two")).isSaved)
        assertEquals(listOf("One", "Two"), store().load().plan.texts())
        assertTrue(folder.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test fun `killed at any write, the plan is the old or the new one`() = runBlocking {
        store().add(coping("One"))
        for (write in 1..2) {
            val killed = TestFiles().apply { killBeforeWrite = write }
            runCatching { PlanStore(folder, killed).add(coping("Two")) }
            val plan = store().load()
            assertNull(plan.problem)
            assertEquals(listOf("One"), plan.plan.texts())
        }
    }

    @Test fun `a file left half written is never read`() = runBlocking {
        store().add(coping("One"))
        file("plan.json.tmp").writeText("{\"format\":\"safety")
        assertEquals(listOf("One"), store().load().plan.texts())
        assertTrue(store().add(coping("Two")).isSaved)
    }

    @Test fun `changes at the same time are all kept`() = runBlocking {
        val store = store()
        List(50) { async { store.add(coping("$it")) } }.awaitAll()
        assertEquals((0 until 50).map { "$it" }.toSet(), store().load().plan.texts().toSet())
    }

    @Test fun `export reads back as the same plan`() = runBlocking {
        val store = store()
        store.add(listOf(coping("One"), PlanItem(PlanSection.CONTACTS, "", "555 0100")))
        store.setOther("Notes")
        val read = PlanFile.read(store.export()) as PlanFile.Reading.Valid
        assertEquals(store.state.value.plan, read.plan)
    }

    @Test fun `adding skips what is there and counts what is new`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        val (result, added) = store.addAll(Plan(listOf(coping("One"), coping("Two")), "Notes"))
        assertTrue(result.isSaved)
        assertEquals(2, added)
        assertEquals(listOf("One", "Two"), store().load().plan.texts())
        assertEquals(0, store.addAll(Plan(listOf(coping("Two")))).second)
        files.full = setOf("*")
        assertEquals(0, store.addAll(Plan(listOf(coping("Three")))).second)
    }

    @Test fun `replacing keeps the old plan, twice over, and brings it back`() = runBlocking {
        val store = store()
        store.add(coping("Original"))
        val other = Plan(listOf(coping("Imported")))
        assertTrue(store.replaceWith(other).isSaved)
        assertTrue(store.replaceWith(Plan(listOf(coping("Imported again")))).isSaved)
        assertEquals(listOf("Imported again"), store().load().plan.texts())
        assertEquals(listOf(listOf("Imported"), listOf("Original")), store().replacedPlans().map { it.plan.texts() })
        store.restore(store.replacedPlans().last())
        assertEquals(listOf("Original"), store().load().plan.texts())
        // The one it took the place of can come back too, and the current one isn't offered.
        assertEquals("Imported again", store.replacedPlans().first().plan.texts().single())
        assertTrue(store.replacedPlans().none { it.plan.texts() == listOf("Original") })
    }

    @Test fun `nothing is replaced when the old plan can't be kept`() = runBlocking {
        val store = store()
        store.add(coping("Original"))
        files.full = setOf("*")
        assertFalse(store.replaceWith(Plan(listOf(coping("Imported")))).isSaved)
        files.full = emptySet()
        assertEquals(listOf("Original"), store().load().plan.texts())
        assertTrue(store.replacedPlans().isEmpty())
    }

    @Test fun `bringing plans back and forth offers each one once`() = runBlocking {
        val store = store()
        store.add(coping("Original"))
        store.replaceWith(Plan(listOf(coping("Imported"))))
        store.replaceWith(Plan(listOf(coping("Imported again"))))
        repeat(3) { store.restore(store.replacedPlans().first()) }
        assertEquals(setOf("Original", "Imported again", "Imported"), store.replacedPlans().map { it.plan.texts().single() }.toSet() + store.load().plan.texts())
        assertEquals(2, store.replacedPlans().size)
    }

    @Test fun `a damaged file that can't be moved aside is not written over`() = runBlocking {
        val store = store()
        store.add(coping("One"))
        store.add(coping("Two"))
        file("plan.json").writeText("damaged, but perhaps not beyond repair")
        files.cantMove = true
        assertEquals(listOf("One"), store().load().plan.texts())
        assertEquals("damaged, but perhaps not beyond repair", file("plan.json").readText())
        assertFalse(store().add(coping("Three")).isSaved)
        files.cantMove = false
        assertTrue(store().add(coping("Three")).isSaved)
        assertEquals(listOf("One", "Three"), store().load().plan.texts())
        assertEquals("damaged, but perhaps not beyond repair", file("damaged").listFiles()!!.single().readText())
    }
}
