package com.moodtools.safetyplan.core

import com.moodtools.safetyplan.core.storage.FileSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.IOException

/** The data both apps are tested against (safetyplan-ios/shared/fixtures, copied here). */
object Fixtures {
    fun bytes(name: String): ByteArray =
        checkNotNull(javaClass.classLoader?.getResourceAsStream("fixtures/$name")) { "No fixture $name" }.use { it.readBytes() }

    fun json(name: String): JsonElement = Json.parseToJsonElement(bytes(name).toString(Charsets.UTF_8))
}

fun JsonElement.at(key: String): JsonElement = (this as JsonObject)[key] ?: JsonNull
fun JsonElement.list(key: String): JsonArray = at(key) as JsonArray
fun JsonElement.text(key: String): String? = at(key).string()
fun JsonElement.string(): String? = if (this is JsonNull) null else (this as JsonPrimitive).content

/** Thrown where the process would have been killed. */
class Killed : Error()

/** The real file system, until told to fail. */
class TestFiles : FileSystem {
    /** Writes to files with these names (or every file, "*") fail as on a full disk. */
    var full: Set<String> = emptySet()

    /** The app is killed just before this write, counted from 1. */
    var killBeforeWrite: Int? = null

    var writes = 0
        private set

    override fun read(file: File): ByteArray? = FileSystem.real.read(file)

    override fun writeAtomically(file: File, bytes: ByteArray) {
        writes += 1
        if (writes == killBeforeWrite) throw Killed()
        if ("*" in full || file.name in full) throw IOException("No space left on device")
        FileSystem.real.writeAtomically(file, bytes)
    }

    /** Moving a file fails. */
    var cantMove = false

    override fun move(from: File, to: File) = if (cantMove) throw IOException("Can't move") else FileSystem.real.move(from, to)
}
