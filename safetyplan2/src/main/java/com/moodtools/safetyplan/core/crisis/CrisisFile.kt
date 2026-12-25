package com.moodtools.safetyplan.core.crisis

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull

/**
 * Reads `lines.json` (shape: overhaul brief, package 1). The whole file is good or none of it is used: one
 * malformed country means something went wrong with all of it. Fields and values added later are not errors:
 * a line of an unknown kind is skipped, and other unknown values only lose their label. The website's
 * tools/check_lines.py is stricter, before a file is published.
 */
object CrisisFile {
    const val SCHEMA = 1

    /** The file, or null when anything in it is wrong. */
    fun read(bytes: ByteArray): CrisisData? = try {
        data(json.decodeFromString<FileShape>(bytes.toString(Charsets.UTF_8)))
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: StackOverflowError) {
        null
    }

    private fun data(file: FileShape): CrisisData {
        require(number(file.schema) == SCHEMA)
        val revision = number(file.revision)
        require(revision >= 0)
        require(file.countries.isNotEmpty())
        val entries = file.countries.map(::entry)
        require(entries.distinctBy { it.id }.size == entries.size)
        for ((_, same) in entries.groupBy { it.region }) require(same.size == 1 || same.all { it.language != null })
        return CrisisData(revision, file.updated, entries)
    }

    private fun entry(shape: EntryShape): CrisisEntry {
        require(REGION.matches(shape.region))
        if (shape.language != null) require(LANGUAGE.matches(shape.language))
        require(shape.id == shape.region + shape.language?.let { "-$it" }.orEmpty())
        return CrisisEntry(
            id = shape.id,
            region = shape.region,
            language = shape.language,
            emergency = shape.emergency.map { number ->
                checkNumber(number.display, number.dial)
                EmergencyNumber(number.display, number.dial, EmergencyService.entries.firstOrNull { it.id == number.service })
            },
            lines = shape.lines.mapNotNull(::line),
        )
    }

    /** Null for a kind this version can't show; what else such a line holds is not looked at. */
    private fun line(element: JsonObject): CrisisLine? {
        val kindName = (element["kind"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        require(!kindName.isNullOrBlank())
        val kind = LineKind.entries.firstOrNull { it.id == kindName } ?: return null
        val shape = json.decodeFromJsonElement<LineShape>(element)
        require(shape.name.isNotBlank())
        if (kind == LineKind.WEB) {
            requireNotNull(shape.url)
        } else {
            val display = requireNotNull(shape.display)
            if (kind == LineKind.CALL && shape.dial == null) {
                require(display.any { it in "*#" } && display.any { it in '0'..'9' })
            } else {
                checkNumber(display, requireNotNull(shape.dial))
            }
        }
        if (shape.url != null) require(HTTPS.matches(shape.url))
        return CrisisLine(
            name = shape.name,
            type = LineType.entries.firstOrNull { it.id == shape.type },
            kind = kind,
            display = shape.display,
            dial = shape.dial,
            keyword = shape.keyword?.takeIf { it.isNotBlank() },
            url = shape.url,
            isFree = shape.free,
            isOpen24h = shape.open24h,
            hours = shape.hours?.takeIf { it.isNotBlank() },
            languages = shape.languages.orEmpty(),
            isForEveryone = shape.audience == null,
            audience = LineAudience.entries.firstOrNull { it.id == shape.audience },
        )
    }

    /** What is dialed must be what is shown. */
    private fun checkNumber(display: String, dial: String) {
        require(DIAL.matches(dial))
        require(display.filter { it in '0'..'9' } == dial.removePrefix("+"))
    }

    /** A whole number, not text that looks like one. */
    private fun number(value: JsonPrimitive): Int {
        require(!value.isString)
        return requireNotNull(value.intOrNull)
    }

    private val REGION = Regex("[A-Z]{2}")
    private val LANGUAGE = Regex("[a-z]{2,3}(-[A-Za-z]{2,4})?")
    private val DIAL = Regex("\\+?[0-9]{1,15}")
    private val HTTPS = Regex("https://[^\\s/@]+\\.[^\\s/@]+(/\\S*)?")

    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class FileShape(
        val schema: JsonPrimitive,
        val revision: JsonPrimitive,
        val updated: String = "",
        val countries: List<EntryShape>,
    )

    @Serializable
    private data class EntryShape(
        val id: String,
        val region: String,
        val language: String? = null,
        val emergency: List<EmergencyShape>,
        val lines: List<JsonObject>,
    )

    @Serializable
    private data class EmergencyShape(val display: String, val dial: String, val service: String? = null)

    @Serializable
    private data class LineShape(
        val name: String,
        val type: String? = null,
        val display: String? = null,
        val dial: String? = null,
        val keyword: String? = null,
        val url: String? = null,
        val free: Boolean? = null,
        val open24h: Boolean? = null,
        val hours: String? = null,
        val languages: List<String>? = null,
        val audience: String? = null,
    )
}
