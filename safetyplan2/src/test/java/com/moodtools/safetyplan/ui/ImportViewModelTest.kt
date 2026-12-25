package com.moodtools.safetyplan.ui

import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.DraftLine
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.ui.share.ImportViewModel
import com.moodtools.safetyplan.ui.share.ImportViewModel.Outcome
import com.moodtools.safetyplan.ui.share.ImportViewModel.Step
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Importing a file: nothing changes before the person answers, and nothing is lost whatever the answer. */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()
    private lateinit var store: PlanStore
    private lateinit var drafts: DraftStore
    private lateinit var model: ImportViewModel

    private val incoming = Plan(listOf(PlanItem(PlanSection.COPING, "Walk"), PlanItem(PlanSection.PLACES, "Park")), other = "Key")

    @Before fun open() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        store = PlanStore(temporary.root, files, Dispatchers.Unconfined)
        drafts = DraftStore(temporary.root, files, Dispatchers.Unconfined)
        model = ImportViewModel(store, drafts) { store.load() }
    }

    @After fun close() = Dispatchers.resetMain()

    private fun has(vararg lines: String) = runBlocking { store.setSection(PlanSection.COPING, lines.map { PlanItem(PlanSection.COPING, it) }) }
    private fun open(plan: Plan) = model.open { PlanFile.write(plan) }
    private val coping get() = store.state.value.plan.items(PlanSection.COPING).map { it.text }

    @Test fun `into an empty app it asks once and imports everything`() {
        open(incoming)
        assertEquals(3, (model.step as Step.Confirm).plan.entryCount)
        assertTrue(store.state.value.plan.isEmpty)
        model.import()
        assertEquals(Step.Done(Outcome.Imported), model.step)
        assertTrue(store.state.value.plan.sameContent(incoming))
        assertTrue(runBlocking { store.replacedPlans() }.isEmpty())
    }

    @Test fun `adding keeps the plan and counts only what is new`() {
        has("Guitar", "Walk")
        open(incoming)
        assertTrue(model.step is Step.Choose)
        model.add()
        assertEquals(Step.Done(Outcome.Added(2)), model.step)
        assertEquals(listOf("Guitar", "Walk"), coping)
        open(incoming)
        model.add()
        assertEquals(Step.Done(Outcome.NothingNew), model.step)
    }

    @Test fun `replacing keeps the old plan to bring back`() {
        has("Guitar")
        open(incoming)
        model.replace()
        assertEquals(Step.Done(Outcome.Replaced), model.step)
        assertEquals(listOf("Walk"), coping)
        val old = runBlocking { store.replacedPlans() }.single()
        runBlocking { store.restore(old) }
        assertEquals(listOf("Guitar"), coping)
        assertTrue(runBlocking { store.replacedPlans() }.first().plan.sameContent(incoming))
    }

    @Test fun `replacing puts unsaved changes away with the old plan`() {
        has("Guitar")
        val id = store.state.value.plan.items.single().id
        runBlocking {
            drafts.set("coping", Draft(listOf(DraftLine(id, "Guitar, outside"), DraftLine("new", "Tea"))))
            drafts.set(DraftStore.OTHER, Draft(other = "Spare key"))
        }
        open(incoming)
        model.replace()
        assertEquals(Step.Done(Outcome.Replaced), model.step)
        assertTrue(store.state.value.plan.sameContent(incoming))
        assertTrue(drafts.drafts.value.isEmpty())
        val old = runBlocking { store.replacedPlans() }.single().plan
        assertEquals(listOf("Guitar", "Guitar, outside", "Tea"), old.items.map { it.text })
        assertEquals("Spare key", old.other)
    }

    @Test fun `a file with thousands of entries is refused`() {
        for ((count, expected) in listOf(2_000 to Step.Confirm::class, 2_001 to Step.BadFile::class)) {
            open(Plan(List(count) { PlanItem(PlanSection.COPING, "$it") }))
            assertEquals(expected, model.step!!::class)
        }
        open(Plan(other = "a".repeat(1_000_001)))
        assertEquals(Step.BadFile, model.step)
    }

    @Test fun `Cancel changes nothing`() {
        has("Guitar")
        open(incoming)
        model.close()
        assertNull(model.step)
        model.replace() // A late second tap.
        assertEquals(listOf("Guitar"), coping)
    }

    @Test fun `a file that isn't a plan, is damaged, newer or empty says so and changes nothing`() {
        has("Guitar")
        val good = PlanFile.write(incoming)
        val newer = good.decodeToString().replace("\"version\": 1", "\"version\": 2").toByteArray()
        for ((bytes, expected) in listOf(
            "Hello".toByteArray() to Step.BadFile, good.copyOf(good.size / 2) to Step.BadFile, ByteArray(0) to Step.BadFile, null to Step.BadFile,
            newer to Step.NewerFile, PlanFile.write(Plan()) to Step.EmptyFile,
        )) {
            model.open { bytes }
            assertEquals(expected, model.step)
            assertEquals(listOf("Guitar"), coping)
        }
    }

    @Test fun `on a full disk nothing changes and it says so`() {
        has("Guitar")
        open(incoming)
        files.full = setOf("*")
        model.replace()
        assertEquals(Step.NotSaved, model.step)
        assertEquals(listOf("Guitar"), coping)
    }
}
