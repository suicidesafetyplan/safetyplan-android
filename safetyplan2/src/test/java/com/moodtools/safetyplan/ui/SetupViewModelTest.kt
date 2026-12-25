package com.moodtools.safetyplan.ui

import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.settings.SettingsStore
import com.moodtools.safetyplan.ui.setup.SetupViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Typing in setup while the line before is still being saved. */
@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()

    /** Runs only when told to: a slow disk. */
    private val disk = StandardTestDispatcher()
    private val store by lazy { PlanStore(temporary.root, files, disk) }
    private val drafts by lazy { DraftStore(temporary.root, files, disk) }
    private val model by lazy { SetupViewModel(store, drafts, SettingsStore(temporary.root, files, disk), CoroutineScope(Dispatchers.Unconfined)) }
    private val lines get() = store.state.value.plan.items.map { it.text }

    @Before fun open() = Dispatchers.setMain(Dispatchers.Unconfined)
    @After fun close() = Dispatchers.resetMain()
    private fun finish() = disk.scheduler.advanceUntilIdle()

    @Test fun `typing on after Enter starts the next line`() {
        model.next()
        finish()
        model.type("Walk")
        model.addTyped()
        assertEquals("the field is empty at once", "", model.typedText)
        model.type("Sing")
        finish()
        assertEquals("Sing", model.typedText)
        model.addTyped()
        finish()
        assertEquals(listOf("Walk", "Sing"), lines)
    }

    @Test fun `a line that can't be saved comes back to the field, before what was typed since`() {
        model.next()
        finish()
        files.full = setOf("plan.json")
        model.type("Walk")
        model.addTyped()
        model.type("Sing")
        finish()
        assertTrue(model.saveFailed)
        assertEquals("Walk\nSing", model.typedText)
        assertEquals("Walk\nSing", drafts.get("setup/warningSigns")?.typedText)
    }
}
