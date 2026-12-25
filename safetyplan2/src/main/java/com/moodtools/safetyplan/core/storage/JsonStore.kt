package com.moodtools.safetyplan.core.storage

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * A small observable value kept in one JSON file: settings and drafts. Not for the plan (`PlanStore` has a
 * backup and says when saving failed). A missing or damaged file is the [default]. The value is in memory at
 * once; the file follows, and [update] says whether it was written.
 */
class JsonStore<T : Any>(
    private val file: File,
    private val serializer: KSerializer<T>,
    private val default: T,
    private val files: FileSystem = FileSystem.real,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private val mutableValue by lazy { MutableStateFlow(read()) }

    /** Reads the file (a few hundred bytes) the first time. */
    val value: StateFlow<T> by lazy { mutableValue.asStateFlow() }

    /** False when it could not be saved (a full disk): the value still counts until the app closes. */
    suspend fun update(change: (T) -> T): Boolean = withContext(io + NonCancellable) {
        lock.withLock {
            val new = change(mutableValue.value)
            mutableValue.value = new
            try {
                files.writeAtomically(file, json.encodeToString(serializer, new).toByteArray(Charsets.UTF_8))
                true
            } catch (_: IOException) {
                false
            }
        }
    }

    private fun read(): T = try {
        files.read(file)?.let { json.decodeFromString(serializer, it.toString(Charsets.UTF_8)) } ?: default
    } catch (_: IOException) {
        default
    } catch (_: SerializationException) {
        default
    } catch (_: IllegalArgumentException) {
        default
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    }
}
