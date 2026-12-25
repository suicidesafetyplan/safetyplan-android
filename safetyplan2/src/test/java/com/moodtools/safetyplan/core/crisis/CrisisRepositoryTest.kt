package com.moodtools.safetyplan.core.crisis

import com.moodtools.safetyplan.core.TestFiles
import com.moodtools.safetyplan.core.crisis.CrisisRepository.Check
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

class CrisisRepositoryTest {
    @get:Rule val temporary = TemporaryFolder()
    private val files = TestFiles()
    private var time = Instant.parse("2026-12-24T17:00:00Z")
    private var builtIn = file(3)
    private var online: () -> ByteArray = { file(4) }
    private val asked = mutableListOf<String>()

    private fun open() = CrisisRepository(
        { builtIn }, temporary.root,
        { url, _ -> asked += url; Fetcher.Response(200, url, online()) },
        files, now = { time },
    )

    private fun file(revision: Int, extra: String = "") =
        """{"schema":1,"revision":$revision,"updated":"2026-12-24",$extra"countries":[{"id":"TD","region":"TD","language":null,"emergency":[{"display":"17","dial":"17","service":"police"}],"lines":[]}]}""".toByteArray()

    private fun CrisisRepository.check() = runBlocking { checkForUpdate() }
    private val CrisisRepository.revision get() = data.value.revision

    @Test fun `the built-in numbers are there with no internet`() {
        online = { throw IOException("offline") }
        val repository = open()
        assertEquals(3, repository.revision)
        assertEquals(Check.UNREACHABLE, repository.check())
        assertEquals(3, repository.revision)
    }

    @Test fun `a phone that blocks the app's internet keeps the built-in numbers`() {
        online = { throw SecurityException("Permission denied (missing INTERNET permission?)") }
        val repository = open()
        assertEquals(Check.UNREACHABLE, repository.check())
        assertEquals(3, repository.revision)
    }

    @Test fun `a newer file is used at once and after a restart`() {
        val repository = open()
        assertEquals(Check.UPDATED, repository.check())
        assertEquals(4, repository.revision)
        assertEquals(4, open().revision)
        assertEquals(listOf("https://suicidesafetyplan.app/crisis/v1/lines.json"), asked)
    }

    @Test fun `once a day, whatever the answer was`() {
        online = { "junk".toByteArray() }
        assertEquals(Check.REFUSED, open().check())
        assertEquals(Check.TOO_SOON, open().check())
        time += Duration.ofHours(23)
        assertEquals(Check.TOO_SOON, open().check())
        time += Duration.ofHours(1)
        online = { file(4) }
        assertEquals(Check.UPDATED, open().check())
        time -= Duration.ofDays(400) // The clock was wrong.
        online = { file(5) }
        assertEquals(Check.UPDATED, open().check())
    }

    @Test fun `a bad file keeps the last good download`() {
        open().check()
        for (bad in listOf("junk".toByteArray(), ByteArray(0), file(9).copyOf(60), file(2))) {
            time += Duration.ofDays(1)
            online = { bad }
            val repository = open()
            repository.check()
            assertEquals(4, repository.revision)
            assertEquals(4, open().revision)
        }
    }

    @Test fun `after an app update the higher revision wins`() {
        open().check()
        builtIn = file(6)
        assertEquals(6, open().revision)
        builtIn = file(3)
        assertEquals(4, open().revision)
    }

    @Test fun `a damaged download on the phone is ignored`() {
        open().check()
        File(temporary.root, "lines.json").writeBytes(ByteArray(50))
        assertEquals(3, open().revision)
    }

    @Test fun `a full disk keeps what there is`() {
        files.full = setOf("lines.json")
        val repository = open()
        assertEquals(Check.UNREACHABLE, repository.check())
        assertEquals(3, repository.revision)
        assertEquals(3, open().revision)
    }

    @Test fun `reading stops when a file is too big`() {
        val bytes = ByteArray(100_000) { it.toByte() }
        assertArrayEquals(bytes, HttpsFetcher.read(ByteArrayInputStream(bytes), 100_000))
        assertThrows(IOException::class.java) { HttpsFetcher.read(ByteArrayInputStream(bytes), 99_999) }
    }
}
