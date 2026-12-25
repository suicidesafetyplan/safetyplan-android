package com.moodtools.safetyplan.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.crisis.CountrySearch
import com.moodtools.safetyplan.ui.crisis.CrisisWords
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The country list's search, in several languages. */
@RunWith(RobolectricTestRunner::class)
class CountrySearchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val options = CountrySearch.options(context.graph.crisis.data.value, CrisisWords(context), "US")

    private fun first(query: String) = CountrySearch.find(options, query).firstOrNull()?.id

    @Test fun english() {
        assertEquals("US", options.first().id)
        assertEquals("AF", options[1].id)
        for ((query, id) in mapOf("UK" to "GB", "england" to "GB", "usa" to "US", "U.S.A." to "US", "spain" to "ES", "TURKIYE" to "TR", "turkey" to "TR", "cote divoire" to "CI", "ivory" to "CI", "  south kor " to "KR", "curacao" to "CW")) {
            assertEquals(query, id, first(query))
        }
        assertEquals(listOf("BE-nl", "BE-fr", "BE-de").toSet(), CountrySearch.find(options, "belg").map { it.id }.toSet())
    }

    @Test @Config(qualifiers = "es") fun spanish() {
        for ((query, id) in mapOf("espana" to "ES", "mexico" to "MX", "japon" to "JP", "germany" to "DE")) assertEquals(query, id, first(query))
        assertEquals("ES", options.first { it.name == "España" }.id)
    }

    @Test @Config(qualifiers = "tr") fun turkish() {
        for ((query, id) in mapOf("ispanya" to "ES", "İTALYA" to "IT", "irlanda" to "IE")) assertEquals(query, id, first(query))
    }

    @Test @Config(qualifiers = "ar") fun arabic() {
        for ((query, id) in mapOf("اسبانيا" to "ES", "إسبانيا" to "ES", "مصر" to "EG")) assertEquals(query, id, first(query))
    }

    @Test @Config(qualifiers = "hi") fun hindi() = assertEquals("IN", first("भारत"))
}
