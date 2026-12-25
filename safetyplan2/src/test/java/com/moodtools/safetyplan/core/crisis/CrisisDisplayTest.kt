package com.moodtools.safetyplan.core.crisis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class CrisisDisplayTest {
    private fun hours(text: String, language: String) = CrisisHours.display(text, Locale.forLanguageTag(language))

    @Test fun `day names in the reader's language, the rest as written`() {
        val text = "Mon–Fri 08:00–20:00, Sat 08:00–16:00; Tue, Thu 09:00–13:00"
        assertEquals(text, hours(text, "en"))
        assertEquals("Mo–Fr 08:00–20:00, Sa 08:00–16:00; Di, Do 09:00–13:00", hours(text, "de"))
        assertEquals("月–金 08:00–20:00", hours("Mon–Fri 08:00–20:00", "ja"))
        assertEquals("09:00–24:00", hours("09:00–24:00", "fr"))
    }

    @Test fun `in right-to-left text each time keeps its order`() {
        assertEquals("\u206609:00–24:00\u2069", hours("09:00–24:00", "he"))
        val arabic = hours("Mon–Fri 08:00–20:00", "ar")
        assertTrue(arabic, arabic.endsWith(" \u206608:00–20:00\u2069") && !arabic.contains("Mon"))
    }

    @Test fun `text in some other form is left alone`() {
        for (text in listOf("Monday to Friday", "Mon to Fri 08:00", "24/7", "")) assertEquals(text, hours(text, "de"))
    }

    @Test fun `links for web and WhatsApp lines`() {
        val line = CrisisLine("Chat", null, LineKind.WHATSAPP, "+34 900", "+34900", "HI THERE", null, null, null, null, emptyList(), true, null)
        assertEquals("https://wa.me/34900?text=HI%20THERE", line.link)
        assertEquals("https://wa.me/34900", line.copy(keyword = null).link)
        assertEquals("https://example.org", line.copy(kind = LineKind.WEB, url = "https://example.org").link)
        assertEquals(null, line.copy(kind = LineKind.CALL).link)
    }

    @Test fun `a region chosen apart from the language`() {
        assertEquals("gb", AndroidCountrySources.region(Locale.forLanguageTag("en-US-u-rg-gbzzzz")))
        assertEquals("US", AndroidCountrySources.region(Locale.forLanguageTag("en-US")))
    }
}
