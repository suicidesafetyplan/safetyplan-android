package com.moodtools.safetyplan.core.plan

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

/**
 * The plan's JSON: the saved file and the exported one are the same, on Android and iPhone. The shape is
 * fixed (overhaul brief, package 5) and tested against the files both apps share (src/test/resources/fixtures).
 */
object PlanFile {
    const val FORMAT = "safetyplan"
    const val VERSION = 1

    /** The name offered when exporting. */
    const val EXPORT_NAME = "My Safety Plan.safetyplan"

    /** For the save dialog and the share sheet: a type Android has no extension of its own for, so the name stays as it is. */
    const val EXPORT_MIME = "application/octet-stream"

    /** Far more than any plan. Stops a wrongly picked video from being read into memory. */
    const val MAX_BYTES = 10 * 1024 * 1024

    /** Far more than anyone writes. A file from elsewhere with more would make the app too slow to use, for good. */
    const val MAX_IMPORT_BYTES = 1_000_000
    const val MAX_IMPORT_ENTRIES = 2_000

    /** What reading a file found. */
    sealed interface Reading {
        data class Valid(val plan: Plan) : Reading

        /** Cut off, not JSON at all, or something in it isn't what a plan holds. */
        data object Damaged : Reading

        /** A good file of some other kind. */
        data object NotAPlan : Reading

        /** A plan written by a later version of the app. */
        data object NewerVersion : Reading
    }

    fun write(plan: Plan): ByteArray = json.encodeToString(
        FileShape(
            format = FORMAT,
            version = VERSION,
            updated = plan.updated.truncatedTo(ChronoUnit.SECONDS).toString(),
            items = plan.items.map { ItemShape(it.id, it.section.id, it.text, it.phone) },
            other = plan.other,
        ),
    ).toByteArray(Charsets.UTF_8)

    /** Reads a file that someone wants to import. */
    fun readImport(bytes: ByteArray): Reading {
        if (bytes.size > MAX_IMPORT_BYTES) return Reading.NotAPlan
        val reading = read(bytes)
        return if (reading is Reading.Valid && reading.plan.entryCount > MAX_IMPORT_ENTRIES) Reading.NotAPlan else reading
    }

    /**
     * Reads a file without changing anything. Extra fields are ignored. Anything that would lose words
     * silently (an unknown section, broken text) refuses the whole file instead.
     */
    fun read(bytes: ByteArray): Reading {
        if (bytes.size > MAX_BYTES) return Reading.NotAPlan
        return try {
            val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
            val root = json.parseToJsonElement(text)
            if (root !is JsonObject || (root["format"] as? JsonPrimitive)?.takeIf { it.isString }?.content != FORMAT) return Reading.NotAPlan
            val version = (root["version"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull ?: return Reading.Damaged
            when {
                version < 1 -> Reading.Damaged
                version > VERSION -> Reading.NewerVersion
                else -> Reading.Valid(plan(json.decodeFromJsonElement<FileShape>(root)))
            }
        } catch (_: CharacterCodingException) {
            Reading.Damaged
        } catch (_: SerializationException) {
            Reading.Damaged
        } catch (_: IllegalArgumentException) {
            Reading.Damaged
        } catch (_: StackOverflowError) {
            Reading.Damaged // Thousands of nested brackets.
        }
    }

    private fun plan(file: FileShape): Plan = Plan(
        items = file.items.map { item ->
            val section = PlanSection.of(item.section) ?: throw IllegalArgumentException("Unknown section")
            PlanItem(section, item.text.orEmpty(), item.phone, id(item.id))
        },
        other = file.other.orEmpty(),
        updated = instant(file.updated),
    ).cleaned()

    private fun id(text: String?): String =
        try {
            text?.takeIf { it.length == 36 }?.let { UUID.fromString(it).toString().uppercase(Locale.ROOT) }
        } catch (_: IllegalArgumentException) {
            null
        } ?: PlanItem.newId()

    private fun instant(text: String?): Instant =
        try {
            text?.let { OffsetDateTime.parse(it).toInstant() }
        } catch (_: DateTimeParseException) {
            null
        } ?: Instant.EPOCH

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
    }

    @Serializable
    private data class FileShape(
        val format: String,
        val version: Int,
        val updated: String? = null,
        val items: List<ItemShape>,
        val other: String? = null,
    )

    @Serializable
    private data class ItemShape(
        val id: String? = null,
        val section: String,
        val text: String? = null,
        val phone: String? = null,
    )
}
