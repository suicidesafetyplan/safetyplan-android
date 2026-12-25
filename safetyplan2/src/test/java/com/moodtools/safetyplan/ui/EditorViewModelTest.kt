package com.moodtools.safetyplan.ui

import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.ui.plan.EditorViewModel
import com.moodtools.safetyplan.ui.plan.EditorViewModel.End
import com.moodtools.safetyplan.ui.plan.SectionInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Editing a section: what Save, Cancel, a closed app and a full disk do. */
@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()
    private val now = Dispatchers.Unconfined
    private lateinit var store: PlanStore
    private lateinit var drafts: DraftStore

    @Before fun open() {
        Dispatchers.setMain(now)
        restart()
    }

    @After fun close() = Dispatchers.resetMain()

    /** The app starts again with what is on the disk. */
    private fun restart() {
        store = PlanStore(File(temporary.root, "plan"), files, now)
        drafts = DraftStore(temporary.root, files, now)
    }

    private fun editor(info: SectionInfo = SectionInfo.COPING, startsTyping: Boolean = false) =
        EditorViewModel(info, startsTyping, store, drafts, CoroutineScope(now)) { store.load() }

    private fun has(vararg lines: String) = runBlocking { assertTrue(store.setSection(PlanSection.COPING, lines.map { PlanItem(PlanSection.COPING, it) }).isSaved) }
    private fun plan(): List<String> = store.state.value.plan.items(PlanSection.COPING).map { it.text }
    private fun EditorViewModel.id(text: String) = lines.first { it.text == text }.id

    @Test fun `changes reach the plan only on Save, and then the draft is gone`() {
        has("Walk", "Guitar")
        val editor = editor()
        assertFalse(editor.hasChanges)
        editor.type(editor.id("Walk"), "Walk the dog")
        editor.add("Take a shower")
        assertTrue(editor.hasChanges)
        assertEquals(listOf("Walk", "Guitar"), plan())
        assertNotNull(drafts.get("coping"))
        editor.save()
        assertEquals(End.SAVED, editor.end)
        assertEquals(listOf("Walk the dog", "Guitar", "Take a shower"), plan())
        assertNull(drafts.get("coping"))
    }

    @Test fun `Cancel throws the changes and the draft away`() {
        has("Walk")
        val editor = editor()
        editor.remove(editor.id("Walk"))
        editor.cancel()
        assertEquals(End.CANCELLED, editor.end)
        assertEquals(listOf("Walk"), plan())
        restart()
        assertFalse(editor().isRestored)
    }

    @Test fun `typing survives the app being closed`() {
        has("Walk")
        editor().run { addLine(); type(lines.last().id, "Call Sa") }
        restart()
        val editor = editor()
        assertTrue(editor.isRestored)
        assertTrue(editor.hasChanges)
        assertEquals(listOf("Walk", "Call Sa"), editor.lines.map { it.text })
        editor.save()
        assertEquals(listOf("Walk", "Call Sa"), plan())
    }

    @Test fun `undoing every change leaves no draft`() {
        has("Walk")
        val editor = editor()
        editor.type(editor.id("Walk"), "Walks")
        editor.type(editor.id("Walks"), "Walk")
        editor.addLine()
        assertNull(drafts.get("coping"))
        assertFalse(editor.hasChanges)
    }

    @Test fun `when Save fails the text and the draft stay, and it can be tried again`() {
        has("Walk")
        val editor = editor()
        editor.add("Guitar")
        files.full = setOf("*")
        editor.save()
        assertTrue(editor.saveFailed)
        assertNull(editor.end)
        assertEquals(listOf("Walk", "Guitar"), editor.lines.map { it.text })
        files.full = emptySet()
        editor.dismissSaveFailed()
        editor.add("Shower") // Still kept as a draft.
        assertEquals(3, drafts.get("coping")?.lines?.size)
        editor.save()
        assertEquals(End.SAVED, editor.end)
        assertEquals(listOf("Walk", "Guitar", "Shower"), plan())
    }

    @Test fun `deleting the last line empties the section`() {
        has("Walk")
        val editor = editor()
        editor.remove(editor.id("Walk"))
        editor.save()
        assertEquals(emptyList<String>(), plan())
        restart()
        editor()
        assertEquals(emptyList<String>(), plan())
    }

    @Test fun `lines move one place at a time and stop at the ends`() {
        has("A", "B", "C")
        val editor = editor()
        assertFalse(editor.move(editor.id("A"), -1))
        assertFalse(editor.move(editor.id("C"), 1))
        assertTrue(editor.move(editor.id("A"), 1))
        assertTrue(editor.move(editor.id("C"), -1))
        editor.save()
        assertEquals(listOf("B", "C", "A"), plan())
    }

    @Test fun `an empty section opens with a line to type in, and examples and Enter use it`() {
        val editor = editor(startsTyping = true)
        val first = editor.lines.single()
        assertEquals(first.id, editor.focusId)
        assertFalse(editor.next(first.id))
        editor.add("Take a shower")
        assertEquals(listOf("Take a shower"), editor.lines.map { it.text })
        assertTrue(editor.next(first.id))
        assertEquals(listOf("Take a shower", ""), editor.lines.map { it.text })
        assertEquals(editor.lines.last().id, editor.focusId)
        editor.addLine()
        assertEquals(2, editor.lines.size)
        editor.save()
        assertEquals(listOf("Take a shower"), plan())
    }

    @Test fun `what an import adds while a section is open is kept`() {
        has("Walk", "Guitar")
        val editor = editor()
        editor.remove(editor.id("Guitar"))
        runBlocking { store.addAll(Plan(listOf(PlanItem(PlanSection.COPING, "From my old phone")))) }
        editor.save()
        assertEquals(listOf("Walk", "From my old phone"), plan())
    }

    @Test fun `what an import adds after the app was closed on a draft is kept`() {
        has("Walk", "Guitar")
        editor().run { remove(id("Guitar")) }
        restart()
        runBlocking { store.load(); store.addAll(Plan(listOf(PlanItem(PlanSection.COPING, "From my old phone")))) }
        editor().save()
        assertEquals(listOf("Walk", "From my old phone"), plan())
    }

    @Test fun `Other keeps its line breaks, and what an import added to it`() {
        runBlocking { store.setOther("Key is with Jo") }
        val editor = editor(SectionInfo.OTHER)
        editor.typeOther("Key is with Sam\n\nCat food in the hall")
        runBlocking { store.addAll(Plan(other = "Blue folder")) }
        editor.save()
        assertEquals("Key is with Sam\n\nCat food in the hall\n\nBlue folder", store.state.value.plan.other)
    }

    @Test fun `a contact can have only a name or only a number`() {
        val editor = editor(SectionInfo.CONTACTS)
        editor.type(editor.lines.single().id, phone = " 555 0100 ")
        editor.add("Sam")
        editor.save()
        val contacts = store.state.value.plan.items(PlanSection.CONTACTS)
        assertEquals(listOf("" to "555 0100", "Sam" to null), contacts.map { it.text to it.phone })
    }

    @Test fun `Backspace in an empty line goes back to the line before`() {
        has("One", "Two")
        val model = editor()
        model.addLine()
        model.focused()
        model.removeBackwards(model.lines.last().id)
        assertEquals(listOf("One", "Two"), model.lines.map { it.text })
        assertEquals(model.id("Two"), model.focusId)
        model.removeBackwards(model.id("One"))
        assertEquals("the first line has none before it", 2, model.lines.size)
    }
}
