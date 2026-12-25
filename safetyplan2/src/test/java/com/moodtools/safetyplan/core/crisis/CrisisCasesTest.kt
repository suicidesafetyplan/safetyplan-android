package com.moodtools.safetyplan.core.crisis

import com.moodtools.safetyplan.core.Fixtures
import com.moodtools.safetyplan.core.at
import com.moodtools.safetyplan.core.list
import com.moodtools.safetyplan.core.settings.Settings
import com.moodtools.safetyplan.core.string
import com.moodtools.safetyplan.core.text
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/** The cases both apps share (crisis-cases.json). */
@RunWith(RobolectricTestRunner::class)
class CrisisCasesTest {
    @get:Rule val temporary = TemporaryFolder()
    private val cases = Fixtures.json("crisis-cases.json")
    private val data = CrisisFile.read(cases.at("file").toString().toByteArray())!!

    private fun CrisisLine.shown() = when {
        kind == LineKind.WEB -> "web:$url"
        isDialedByHand -> "hand:$display"
        else -> "${kind.id}:$dial"
    }

    private fun JsonElement.strings(key: String) = list(key).map { it.string() }

    @Test fun `which country, and which lines`() {
        assertTrue(cases.list("resolve").size >= 26)
        for (case in cases.list("resolve")) {
            val sources = object : CountrySources {
                override fun regions() = case.strings("regions")
                override fun languages() = case.strings("languages").filterNotNull()
            }
            val found = CrisisResolver.resolve(data, case.text("chosen"), sources)
            val expected = case.at("expect")
            val note = case.text("note")
            assertEquals(note, expected.text("entry"), found.entry?.id)
            assertEquals(note, expected.text("country"), found.region)
            assertEquals(note, expected.strings("emergency"), found.emergency.map { it.dial })
            assertEquals(note, expected.text("main"), found.mainLine?.shown())
            assertEquals(note, expected.text("text"), found.textLine?.shown())
            assertEquals(note, expected.strings("others"), found.otherLines.map { it.shown() })
            assertEquals(note, expected.text("findAHelpline"), found.showsFindAHelpline.toString())
        }
    }

    @Test fun `a place with no emergency number has none, not a neighbour's`() {
        val file = """{"schema":1,"revision":1,"updated":"2026-12-24","countries":[
            {"id":"NZ","region":"NZ","language":null,"emergency":[{"display":"111","dial":"111","service":"all"}],"lines":[]},
            {"id":"TK","region":"TK","language":null,"emergency":[],"lines":[]}]}"""
        val sources = object : CountrySources {
            override fun regions() = listOf("tk", "nz")
            override fun languages() = listOf("en")
        }
        val found = CrisisResolver.resolve(CrisisFile.read(file.toByteArray())!!, null, sources)
        assertEquals("TK", found.region)
        assertEquals(emptyList<EmergencyNumber>(), found.emergency)
        assertTrue(found.showsFindAHelpline)
    }

    @Test fun `are you in Spain`() {
        for (case in cases.list("timeZones")) {
            val region = CountrySuggestion.regionOf(case.text("zone")!!)
            val asked = case.strings("asked").filterNotNull().toSet()
            assertEquals("${case.text("note")}: ${case.text("zone")}", case.text("expect"), CountrySuggestion.suggest(data, region, case.text("current"), asked))
        }
    }

    @Test fun `an answer is remembered, and going home is automatic again`() {
        val yes = CountrySuggestion.answered(Settings(), "ES", accepted = true, automaticRegion = "GB")
        assertEquals(Settings(country = "ES", askedCountries = setOf("ES")), yes)
        assertEquals(Settings(country = null, askedCountries = setOf("ES", "GB")), CountrySuggestion.answered(yes, "GB", accepted = true, automaticRegion = "GB"))
        assertEquals(Settings(askedCountries = setOf("ES")), CountrySuggestion.answered(Settings(), "ES", accepted = false, automaticRegion = "GB"))
    }

    @Test fun `which files are good`() {
        assertTrue(cases.list("validate").size >= 33)
        for (case in cases.list("validate")) {
            val read = CrisisFile.read(case.at("file").toString().toByteArray())
            assertEquals(case.text("note"), case.text("valid"), (read != null).toString())
        }
    }

    @Test fun `which downloads are used`() {
        assertTrue(cases.list("accept").size >= 16)
        for (case in cases.list("accept")) {
            val number = { key: String -> case.text(key)!!.toInt() }
            val body = file(number("revision"), number("countriesInDownload"))
            val padded = body + ByteArray(maxOf(0, number("bytes") - body.size)) { ' '.code.toByte() }
            val repository = CrisisRepository(
                builtIn = { file(number("revisionInUse"), number("countriesBuiltIn")) },
                folder = temporary.newFolder(),
                fetcher = { _, _ -> Fetcher.Response(number("status"), case.text("finalURL")!!, padded) },
            )
            val result = runBlocking { repository.checkForUpdate() }
            assertEquals(case.text("note"), case.text("use"), (result == CrisisRepository.Check.UPDATED).toString())
            assertEquals(case.text("note"), if (case.text("use") == "true") number("revision") else number("revisionInUse"), repository.data.value.revision)
        }
    }

    private fun file(revision: Int, countries: Int): ByteArray = Locale.getISOCountries().take(countries).joinToString(
        ",", """{"schema":1,"revision":$revision,"updated":"2026-12-24","countries":[""", "]}",
    ) { """{"id":"$it","region":"$it","language":null,"emergency":[{"display":"112","dial":"112","service":"all"}],"lines":[]}""" }.toByteArray()
}
