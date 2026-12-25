package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.settings.Settings
import com.moodtools.safetyplan.core.settings.SettingsStore
import com.moodtools.safetyplan.core.settings.SetupStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Drafts and settings. */
class SmallStoresTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()
    private fun drafts() = DraftStore(temporary.root, files)
    private fun settings() = SettingsStore(temporary.root, files)

    @Test fun `a draft survives the app closing, until it is cleared`() = runBlocking {
        val draft = Draft(listOf(DraftLine("1", "Walk"), DraftLine("2")), typedText = "Half a thou")
        drafts().set("coping", draft)
        drafts().set(DraftStore.OTHER, Draft(other = "Notes"))
        assertEquals(draft, drafts().get("coping"))
        drafts().clear("coping")
        assertNull(drafts().get("coping"))
        assertEquals("Notes", drafts().get(DraftStore.OTHER)?.other)
    }

    @Test fun `on a full disk a draft still counts until the app closes`() = runBlocking {
        val store = drafts()
        files.full = setOf("*")
        assertFalse(store.set("coping", Draft(typedText = "Half")))
        assertEquals("Half", store.get("coping")?.typedText)
    }

    @Test fun `settings are kept, and damage means defaults`() = runBlocking {
        assertEquals(Settings(), settings().settings.value)
        settings().update { it.copy(country = "BE-nl", askedCountries = setOf("ES"), setup = SetupStatus.IN_PROGRESS, setupStep = 3) }
        assertEquals(Settings("BE-nl", setOf("ES"), SetupStatus.IN_PROGRESS, 3), settings().settings.value)
        File(temporary.root, "settings.json").writeText("{\"country\":\"GB\",\"later\":1,\"setup\":\"SOMETHING_NEW\"}")
        assertEquals(Settings("GB"), settings().settings.value)
        File(temporary.root, "settings.json").writeBytes(ByteArray(20))
        assertEquals(Settings(), settings().settings.value)
        assertTrue(settings().chooseCountry("FR"))
    }
}
