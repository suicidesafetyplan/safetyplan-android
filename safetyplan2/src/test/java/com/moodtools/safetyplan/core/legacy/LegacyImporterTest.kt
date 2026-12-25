package com.moodtools.safetyplan.core.legacy

import com.moodtools.safetyplan.core.Killed
import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LegacyImporterTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()
    private var old = LegacyData(
        safetyPlan = mapOf(
            "WARNINGSIGN1" to "Pacing \uD83D\uDE1F", "WARNINGSIGN7" to "Not sleeping", "REASONTOLIVE" to "My dog", "COPINGSTRATEGY2" to "Walk", "COPINGSTRATEGY3" to "Walk",
            "NAME1" to "Sam", "NUMBER1" to "555 0101", "NUMBER4" to "555 0104", "EXTRANOTE" to "Line one\n" + "long ".repeat(10_000),
        ),
        friendsFamily = mapOf("FRIENDSFAMILYNUMBER1" to "Sam", "FRIENDSFAMILYNUMBER2" to "Mum"),
        phoneNumbers = mapOf("COUNSELORNUMBER" to "555 0199"),
        wasUsed = true,
    )
    private var labels = LegacyLabels("Therapist", "Psychiatrist")

    /** A launch of the app: everything is read from the disk again. */
    private class App(val store: PlanStore, val importer: LegacyImporter)

    private fun open(files: TestFiles = this.files): App {
        val store = PlanStore(File(temporary.root, "plan"), files)
        return App(store, LegacyImporter({ old }, store, temporary.root, { labels }, files))
    }

    private fun Plan.lines() = items.map { Triple(it.section.id, it.text, it.phone) }
    private fun saved(): Plan = runBlocking { open().store.load().plan }
    private val everything = listOf(
        Triple("warningSigns", "Pacing \uD83D\uDE1F", null), Triple("warningSigns", "Not sleeping", null),
        Triple("coping", "Walk", null), Triple("coping", "Walk", null), Triple("reasonsToLive", "My dog", null),
        Triple("contacts", "Sam", "555 0101"), Triple("contacts", "", "555 0104"), Triple("contacts", "Mum", null), Triple("contacts", "Therapist", "555 0199"),
    )

    @Test fun `everything arrives, once`() = runBlocking {
        assertEquals(LegacyImport.Imported(10), open().importer.run())
        assertEquals(everything, saved().lines())
        assertEquals(old.safetyPlan["EXTRANOTE"]!!.trim(), saved().other)
        assertEquals(LegacyImport.NothingToDo, open().importer.run())
        assertEquals(everything, saved().lines())
    }

    @Test fun `a number with no digits in it is kept, and the app still opens`() = runBlocking {
        old = LegacyData(safetyPlan = mapOf("NAME1" to "Sam", "NUMBER1" to "Cell #", "NAME2" to "Mum", "NUMBER2" to "***", "NUMBER3" to "#"), wasUsed = true)
        assertEquals(LegacyImport.Imported(3), open().importer.run())
        assertEquals(LegacyImport.NothingToDo, open().importer.run())
        assertEquals(listOf("Cell #", "***", "#"), saved().items.map { it.phone })
    }

    @Test fun `what is deleted after the import stays deleted`() = runBlocking {
        val app = open()
        app.importer.run()
        app.store.setSection(PlanSection.COPING, emptyList())
        open().importer.run()
        assertTrue(saved().items(PlanSection.COPING).isEmpty())
    }

    @Test fun `a new person, and an old one with an empty plan`() = runBlocking {
        for (data in listOf(LegacyData(), LegacyData(mapOf("WARNINGSIGN1" to "", "NAME1" to " "), wasUsed = true))) {
            old = data
            assertEquals(LegacyImport.NothingToDo, open().importer.run())
            assertTrue(saved().isEmpty)
        }
    }

    @Test fun `old data that comes later, from a backup, is still found`() = runBlocking {
        val backup = old
        old = LegacyData()
        val app = open()
        app.importer.run()
        app.store.add(PlanItem(PlanSection.COPING, "Tea"))
        old = backup
        assertEquals(LegacyImport.Imported(10), open().importer.run())
        assertEquals(10, saved().items.size)
        assertEquals("Tea", saved().items.first().text)
    }

    @Test fun `two launches at once import once`() = runBlocking {
        val app = open()
        val results = List(4) { async { app.importer.run() } }.awaitAll()
        assertEquals(1, results.count { it is LegacyImport.Imported })
        assertEquals(everything, saved().lines())
    }

    @Test fun `a full disk, then new lines, then a retry keeps both`() = runBlocking {
        files.full = setOf("*")
        val result = open().importer.run() as LegacyImport.Incomplete
        assertFalse(result.isSaved)
        assertEquals(everything, result.readable.lines())
        files.full = emptySet()
        val app = open()
        app.store.add(listOf(PlanItem(PlanSection.COPING, "Tea"), PlanItem(PlanSection.CONTACTS, "Sam", "(555) 0101")))
        app.store.setOther("New notes")
        assertEquals(LegacyImport.Imported(9), open().importer.run())
        val plan = saved()
        assertEquals(listOf("Tea", "Walk", "Walk"), plan.items(PlanSection.COPING).map { it.text })
        assertEquals(listOf("Sam" to "(555) 0101", "" to "555 0104", "Mum" to null, "Therapist" to "555 0199"), plan.items(PlanSection.CONTACTS).map { it.text to it.phone })
        assertTrue(plan.other.startsWith("New notes\n\nLine one"))
        assertEquals(LegacyImport.NothingToDo, open().importer.run())
    }

    @Test fun `killed at every write in turn, the next launch finishes with nothing lost or doubled`() = runBlocking {
        var kills = 0
        for (write in 1..4) {
            temporary.root.listFiles()!!.forEach { it.deleteRecursively() }
            val app = open(TestFiles().apply { killBeforeWrite = write })
            if (runCatching { app.importer.run() }.exceptionOrNull() is Killed) kills += 1
            labels = LegacyLabels("Therapeut", "Psychiater") // Another language by the next launch.
            open().importer.run()
            labels = LegacyLabels("Therapist", "Psychiatrist")
            assertEquals("write $write", 9, saved().items.size)
            assertEquals("write $write", 1, saved().items.count { it.phone == "555 0199" })
        }
        assertTrue("it was really killed", kills >= 2)
    }

    @Test fun `a damaged old file gives what can be read, once, and is tried again`() = runBlocking {
        val whole = old
        old = LegacyData(mapOf("COPINGSTRATEGY2" to "Walk"), wasUsed = true, isDamaged = true)
        assertTrue((open().importer.run() as LegacyImport.Incomplete).isSaved)
        val app = open()
        app.store.delete(app.store.load().plan.items.single().id)
        assertEquals(LegacyImport.NothingToDo, open().importer.run())
        assertTrue("a deleted line stays deleted", saved().isEmpty)
        old = whole
        assertEquals(LegacyImport.Imported(10), open().importer.run())
        assertEquals(everything, saved().lines())
    }

    @Test fun `a line deleted after a damaged file stays deleted in another language too`() = runBlocking {
        old = old.copy(isDamaged = true)
        open().importer.run()
        val app = open()
        app.store.delete(app.store.load().plan.items.first { it.text == "Not sleeping" }.id)
        labels = LegacyLabels("Terapeuta", "Psiquiatra")
        assertEquals(LegacyImport.NothingToDo, open().importer.run())
        assertTrue(saved().items.none { it.text == "Not sleeping" })
    }

    @Test fun `when the new plan is lost entirely, the old one is read again`() = runBlocking {
        open().importer.run()
        for (name in listOf("plan.json", "plan-backup.json")) File(temporary.root, "plan/$name").writeText("junk")
        assertEquals(LegacyImport.Imported(10), open().importer.run())
        assertEquals(everything, saved().lines())
        assertEquals(2, File(temporary.root, "plan/damaged").listFiles()!!.size)
    }
}
