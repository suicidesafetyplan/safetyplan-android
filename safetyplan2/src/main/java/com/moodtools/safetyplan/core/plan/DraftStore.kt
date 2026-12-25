package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.storage.FileSystem
import com.moodtools.safetyplan.core.storage.JsonStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

/** One line in an open editor. [id] is the plan line's own id, so Save changes that line and not a copy. */
@Serializable
data class DraftLine(val id: String, val text: String = "", val phone: String = "")

/** An open editor: its lines (blank ones too), or the text of Other, and what is typed in a field but not added yet. */
@Serializable
data class Draft(
    val lines: List<DraftLine> = emptyList(),
    val other: String = "",
    val typedText: String = "",
    val typedPhone: String = "",
    /** The plan's lines when the editor opened. One added since (an import) isn't one the person took out: Save keeps it. */
    val openedIds: List<String> = emptyList(),
    /** Other when the editor opened, for the same reason. */
    val openedOther: String = "",
)

/**
 * What someone is typing, kept while they type so a call or a closed app doesn't lose it. Never part of the
 * plan, an export or a PDF. Save and Cancel both [clear] it.
 */
class DraftStore(folder: File, files: FileSystem = FileSystem.real, io: CoroutineDispatcher = Dispatchers.IO) {
    private val store = JsonStore(
        File(folder, "drafts.json"), MapSerializer(String.serializer(), Draft.serializer()), emptyMap(), files, io,
    )

    /** Every open draft, by its key: a section's `id`, or [OTHER]. */
    val drafts: StateFlow<Map<String, Draft>> get() = store.value

    fun get(key: String): Draft? = drafts.value[key]

    /** Keeps [draft]. False when it could not be saved; it still counts until the app closes. */
    suspend fun set(key: String, draft: Draft): Boolean = store.update { it + (key to draft) }

    suspend fun clear(key: String): Boolean = store.update { it - key }

    companion object {
        const val OTHER = "other"
    }
}
