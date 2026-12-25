package com.moodtools.safetyplan.core.crisis

import com.moodtools.safetyplan.core.storage.FileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException

/** Fetches a page. The real one is [HttpsFetcher]. */
fun interface Fetcher {
    /** Fails when there is more than [maxBytes]. */
    @Throws(IOException::class)
    fun fetch(url: String, maxBytes: Int): Response

    class Response(
        val status: Int,
        /** Where it came from in the end, after any redirect. */
        val finalUrl: String,
        val body: ByteArray,
    )
}

/**
 * Every country's hotlines. The file built into the app is there at once, with no internet; a newer one from
 * the website only updates it.
 *
 * @param builtIn reads the app's own `lines.json`.
 * @param folder where the last good download is kept: in `noBackupFilesDir`, so it stays on this phone.
 */
class CrisisRepository(
    private val builtIn: () -> ByteArray,
    folder: File,
    private val fetcher: Fetcher = HttpsFetcher,
    private val files: FileSystem = FileSystem.real,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Instant = Instant::now,
) {
    private val download = File(folder, "lines.json")
    private val lastCheck = File(folder, "last-check")
    private val lock = Mutex()

    private val builtInData: CrisisData by lazy {
        checkNotNull(CrisisFile.read(builtIn())) { "The built-in lines.json is not valid" }
    }

    private val mutableData by lazy {
        val downloaded = try {
            files.read(download)?.let(CrisisFile::read)
        } catch (_: IOException) {
            null
        }
        MutableStateFlow(if (downloaded != null && downloaded.revision > builtInData.revision) downloaded else builtInData)
    }

    /** The numbers to use now: the built-in file or the last download, whichever has the higher revision. */
    val data: StateFlow<CrisisData> by lazy { mutableData.asStateFlow() }

    enum class Check { TOO_SOON, UPDATED, NOT_NEWER, REFUSED, UNREACHABLE }

    /**
     * Looks for a newer file, at most once a day. Call it whenever the app opens. Nothing about the person or
     * the phone is in the request, and anything wrong with the answer leaves the numbers as they are.
     */
    suspend fun checkForUpdate(): Check = withContext(io) {
        lock.withLock {
            val time = now()
            if (!isDue(time)) return@withLock Check.TOO_SOON
            try {
                files.writeAtomically(lastCheck, time.toString().toByteArray())
            } catch (_: IOException) {
                return@withLock Check.UNREACHABLE // No room for the date means no room for the file.
            }
            val response = try {
                fetcher.fetch(URL, MAX_BYTES)
            } catch (_: Exception) { // Also a SecurityException, on phones that can block one app's internet.
                return@withLock Check.UNREACHABLE
            }
            val new = accepted(response) ?: return@withLock Check.REFUSED
            if (new.revision <= data.value.revision) return@withLock Check.NOT_NEWER
            try {
                files.writeAtomically(download, response.body)
            } catch (_: IOException) {
                return@withLock Check.UNREACHABLE
            }
            mutableData.value = new
            Check.UPDATED
        }
    }

    private fun isDue(time: Instant): Boolean {
        val last = try {
            files.read(lastCheck)?.let { Instant.parse(it.toString(Charsets.UTF_8)) }
        } catch (_: IOException) {
            null
        } catch (_: DateTimeParseException) {
            null
        } ?: return true
        // A date in the future means the phone's clock was wrong once.
        return time < last || Duration.between(last, time) >= INTERVAL
    }

    private fun accepted(response: Fetcher.Response): CrisisData? {
        if (response.status != 200 || response.body.size >= MAX_BYTES || !isOurs(response.finalUrl)) return null
        val new = CrisisFile.read(response.body) ?: return null
        return new.takeIf { it.entries.size * 10 >= builtInData.entries.size * 9 }
    }

    private fun isOurs(url: String): Boolean = try {
        val address = URI(url)
        address.scheme.equals("https", ignoreCase = true) && address.host.equals(HOST, ignoreCase = true) && address.port in setOf(-1, 443)
    } catch (_: URISyntaxException) {
        false
    }

    companion object {
        const val HOST = "suicidesafetyplan.app"
        const val URL = "https://$HOST/crisis/v1/lines.json"

        /** A file this big or bigger is refused. */
        const val MAX_BYTES = 2_000_000
        val INTERVAL: Duration = Duration.ofDays(1)
    }
}
