package com.moodtools.safetyplan.core.legacy

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Real preferences files, as the old app and Android wrote them. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PreferencesLegacySourceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
    private fun write(name: String, text: String) = File(folder, name).writeText(text)
    private fun read() = PreferencesLegacySource(context).read()

    @Test fun `a new person`() {
        assertEquals(LegacyData(), read())
        assertTrue("nothing is created", folder.listFiles().orEmpty().isEmpty())
    }

    @Test fun `all four files, unchanged by reading`() {
        write("SafetyPlan.xml", HEAD + "<map>\n    <string name=\"NAME1\">Sam &amp; Jo</string>\n    <string name=\"NUMBER1\"></string>\n    <string name=\"EXTRANOTE\">One&#10;Two \uD83D\uDE0A</string>\n</map>\n")
        write("FriendsFamily.xml", HEAD + "<map><string name=\"FRIENDSFAMILYNUMBER1\">Mum</string></map>")
        write("PhoneNumbers.xml", HEAD + "<map><string name=\"COUNSELORNUMBER\">555 0199</string></map>")
        write("${context.packageName}_preferences.xml", HEAD + "<map><boolean name=\"previouslystarted\" value=\"true\" /></map>")
        val before = folder.listFiles()!!.associate { it.name to it.readText() }
        val data = read()
        assertEquals(mapOf("NAME1" to "Sam & Jo", "NUMBER1" to "", "EXTRANOTE" to "One\nTwo \uD83D\uDE0A"), data.safetyPlan)
        assertEquals("Mum", data.friendsFamily["FRIENDSFAMILYNUMBER1"])
        assertEquals("555 0199", data.phoneNumbers["COUNSELORNUMBER"])
        assertTrue(data.wasUsed)
        assertFalse(data.isDamaged)
        assertEquals(before, folder.listFiles()!!.associate { it.name to it.readText() })
    }

    @Test fun `opened once with nothing written still counts as used`() {
        write("${context.packageName}_preferences.xml", HEAD + "<map><boolean name=\"previouslystarted\" value=\"true\" /></map>")
        write("SafetyPlan.xml", "$HEAD<map />\n")
        assertEquals(LegacyData(wasUsed = true), read())
    }

    @Test fun `a file cut off halfway`() {
        write("SafetyPlan.xml", HEAD + "<map><string name=\"NAME1\">Sam</string><string name=\"WARNINGSIGN1\">Not sle")
        val data = read()
        assertTrue(data.isDamaged && data.wasUsed)
        assertEquals(mapOf("NAME1" to "Sam", "WARNINGSIGN1" to "Not sle"), data.safetyPlan)
        assertTrue(File(folder, "SafetyPlan.xml").readText().endsWith("Not sle"))
    }

    @Test fun `an empty file is damage, not an empty plan`() {
        write("SafetyPlan.xml", "")
        assertTrue(read().isDamaged)
    }

    private companion object {
        const val HEAD = "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
    }
}
