package com.moodtools.safetyplan.core.crisis

import androidx.test.core.app.ApplicationProvider
import com.moodtools.safetyplan.AppGraph
import com.moodtools.safetyplan.core.list
import com.moodtools.safetyplan.core.text
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The hotline file inside the app. */
@RunWith(RobolectricTestRunner::class)
class BuiltInLinesTest {
    @Test fun `ways to reach one service share a card, and every line is on one`() {
        val bytes = ApplicationProvider.getApplicationContext<android.app.Application>().assets.open(AppGraph.CRISIS_ASSET).use { it.readBytes() }
        val data = checkNotNull(CrisisFile.read(bytes))
        fun cards(id: String) = checkNotNull(data.entry(id)).cards
        fun shown(lines: List<CrisisLine>) = lines.map { "${it.kind.id} ${it.display}" }
        assertEquals(listOf("call 988", "text 988"), shown(cards("US").main))
        assertEquals(listOf("text 741741"), shown(cards("US").text))
        assertEquals(listOf(LineAudience.VETERANS, LineAudience.DEAF), cards("US").more.map { it.audience })
        // Austria's chat has hours of its own, so it isn't under "Open 24 hours". Uruguay's *0767 is dialed by hand.
        assertEquals(listOf(1, 1), listOf("AT", "UY").map { cards(it).main.size })
        for (entry in data.entries) {
            val all = entry.cards.run { main + text + more }
            assertEquals(entry.id, entry.lines.size to entry.lines.toSet(), all.size to all.toSet())
            assertEquals(entry.id, entry.mainLine, entry.cards.main.firstOrNull())
        }
    }

    @Test fun `every country and every line loads, with every label, and nothing is skipped`() {
        val bytes = ApplicationProvider.getApplicationContext<android.app.Application>().assets.open(AppGraph.CRISIS_ASSET).use { it.readBytes() }
        val written = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).list("countries")
        val read = checkNotNull(CrisisFile.read(bytes)) { "The built-in file was refused" }.entries
        assertEquals(written.map { it.text("id") }, read.map { it.id })
        for ((country, entry) in written.zip(read)) {
            assertEquals(entry.id, country.list("emergency").map { it.text("dial") to it.text("service") }, entry.emergency.map { it.dial to it.service?.id })
            assertEquals(
                entry.id,
                country.list("lines").map { line -> listOf("name", "kind", "type", "display", "dial", "keyword", "url", "audience").map(line::text) },
                entry.lines.map { listOf(it.name, it.kind.id, it.type?.id, it.display, it.dial, it.keyword, it.url, it.audience?.id) },
            )
        }
    }
}
