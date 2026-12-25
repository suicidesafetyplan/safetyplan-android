package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.storage.FileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit

/** What the app knows about the plan now. */
data class PlanState(
    /** False only until the file has been read. Show nothing about the plan before then. */
    val isLoaded: Boolean = false,
    /** Always what is on the disk: a change shows once it is saved. */
    val plan: Plan = Plan(),
    val problem: PlanProblem? = null,
)

/** Something went wrong with the saved plan. Damaged files are always kept, never deleted. */
sealed interface PlanProblem {
    /** The plan file was damaged and the copy before the last change is shown. */
    data class BackupUsed(val from: Instant) : PlanProblem

    /** Neither the plan file nor its backup could be read. */
    data object Unreadable : PlanProblem
}

/** How a change went. On [Failed] nothing changed, on the disk or in [PlanStore.state]: keep what was typed on screen. */
sealed interface SaveResult {
    data object Saved : SaveResult
    data class Failed(val cause: IOException) : SaveResult

    val isSaved: Boolean get() = this is Saved
}

/** An old plan kept when another replaced it. */
data class ReplacedPlan(val id: String, val replacedAt: Instant, val plan: Plan)

/**
 * The plan: one small file (`files/plan/plan.json`), and a copy of it as it was before the last change
 * (`plan-backup.json`). Changes are saved one after another, each finishing even if the screen that asked
 * for it closes.
 */
class PlanStore(
    private val folder: File,
    private val files: FileSystem = FileSystem.real,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Instant = Instant::now,
) {
    private val main = File(folder, "plan.json")
    private val backup = File(folder, "plan-backup.json")
    private val replacedFolder = File(folder, "replaced")
    private val damagedFolder = File(folder, "damaged")

    private val mutableState = MutableStateFlow(PlanState())
    val state: StateFlow<PlanState> = mutableState.asStateFlow()

    private val lock = Mutex()

    /** Reads the plan, once. Later calls return what is there. */
    suspend fun load(): PlanState = exclusively { loaded() }

    /** Adds one line at the end of its section. Blank lines add nothing. */
    suspend fun add(item: PlanItem): SaveResult = add(listOf(item))

    suspend fun add(items: List<PlanItem>): SaveResult = change { plan -> plan.copy(items = plan.items + items) }

    /** Changes a line's words (and number), found by its id. A line left blank is removed. */
    suspend fun edit(item: PlanItem): SaveResult =
        change { plan -> plan.copy(items = plan.items.map { if (it.id == item.id) item else it }) }

    suspend fun delete(id: String): SaveResult = change { plan -> plan.copy(items = plan.items.filterNot { it.id == id }) }

    /** Undo for [delete]: puts [item] back at [index] of its section. */
    suspend fun insert(item: PlanItem, index: Int): SaveResult = change { plan ->
        val section = plan.items(item.section).filterNot { it.id == item.id }.toMutableList()
        section.add(index.coerceIn(0, section.size), item)
        plan.withSection(item.section, section)
    }

    /** Puts a section's lines in the order of [ids]. Lines not named keep their order, after the named ones. */
    suspend fun reorder(section: PlanSection, ids: List<String>): SaveResult = change { plan ->
        val place = ids.withIndex().associate { (index, id) -> id to index }
        plan.withSection(section, plan.items(section).sortedBy { place[it.id] ?: Int.MAX_VALUE })
    }

    /** Save in a section's editor: these are now all its lines, in this order. An empty list empties the section. */
    suspend fun setSection(section: PlanSection, items: List<PlanItem>): SaveResult =
        change { plan -> plan.withSection(section, items.map { it.copy(section = section) }) }

    suspend fun setOther(text: String): SaveResult = change { it.copy(other = text) }

    /** The file to export: the plan as it is now. */
    suspend fun export(): ByteArray = exclusively { PlanFile.write(loaded().plan) }

    /** "Add to my plan". Skips what is already there. The number is how many entries were added. */
    suspend fun addAll(incoming: Plan): Pair<SaveResult, Int> {
        var added = 0
        val result = change { plan -> PlanMerge.add(plan, incoming).also { added = it.added }.plan }
        return result to if (result.isSaved) added else 0
    }

    /**
     * "Replace my plan". The current plan is first kept in a file of its own ([replacedPlans]); if that
     * fails, nothing is replaced. Every replaced plan is kept, so importing twice can't lose the first one.
     */
    suspend fun replaceWith(incoming: Plan): SaveResult = exclusively { replace(incoming) }

    /** The plans kept by [replaceWith] that differ from the current one and from each other, newest first. */
    suspend fun replacedPlans(): List<ReplacedPlan> = exclusively {
        val current = loaded().plan
        replaced().fold(emptyList()) { kept, old -> if (old.plan.sameContent(current) || kept.any { it.plan.sameContent(old.plan) }) kept else kept + old }
    }

    /** Brings a replaced plan back. The current plan is kept in its place, so this can be undone too. */
    suspend fun restore(replaced: ReplacedPlan): SaveResult = exclusively { replace(replaced.plan) }

    /** The person has seen the notice about a damaged file. */
    suspend fun dismissProblem() = exclusively { mutableState.value = mutableState.value.copy(problem = null) }

    // Everything below runs inside [exclusively].

    private suspend fun <T> exclusively(block: () -> T): T =
        withContext(io + NonCancellable) { lock.withLock { block() } }

    private suspend fun change(edit: (Plan) -> Plan): SaveResult = exclusively { save(edit(loaded().plan)) }

    private fun save(edited: Plan): SaveResult {
        val current = loaded().plan
        val clean = edited.cleaned()
        if (clean.items == current.items && clean.other == current.other) return SaveResult.Saved
        val plan = clean.copy(updated = now().truncatedTo(ChronoUnit.SECONDS))
        return try {
            keepBackup()
            writeChecked(main, plan)
            mutableState.value = mutableState.value.copy(plan = plan)
            SaveResult.Saved
        } catch (e: IOException) {
            SaveResult.Failed(e)
        }
    }

    private fun replace(incoming: Plan): SaveResult {
        val current = loaded().plan
        if (current.sameContent(incoming.cleaned())) return SaveResult.Saved
        try {
            if (!current.isEmpty) writeChecked(unusedFile(replacedFolder, "plan"), current)
        } catch (e: IOException) {
            return SaveResult.Failed(e)
        }
        return save(incoming)
    }

    private fun loaded(): PlanState {
        mutableState.value.let { if (it.isLoaded) return it }
        val saved = readPlan(main)
        val state = if (saved is Reading.Good) {
            PlanState(true, saved.plan)
        } else {
            val copy = readPlan(backup)
            when {
                copy is Reading.Good -> {
                    try {
                        setAside(main)
                        files.writeAtomically(main, PlanFile.write(copy.plan))
                    } catch (_: IOException) {
                        // Nothing was written over the damaged file, and the backup is read again next time.
                    }
                    PlanState(true, copy.plan, PlanProblem.BackupUsed(copy.plan.updated))
                }
                saved is Reading.None && copy is Reading.None -> PlanState(true)
                else -> PlanState(true, problem = PlanProblem.Unreadable)
            }
        }
        mutableState.value = state
        return state
    }

    /** The current file becomes the backup, but a damaged one never replaces a good backup: it is moved aside. */
    private fun keepBackup() {
        when (val saved = readPlan(main)) {
            is Reading.Good -> writeChecked(backup, saved.plan)
            Reading.Bad -> setAside(main)
            Reading.None -> Unit
        }
        if (readPlan(backup) == Reading.Bad) setAside(backup)
    }

    /** Writes, reads back and compares, so a file is only trusted when it really holds the plan. */
    private fun writeChecked(file: File, plan: Plan) {
        files.writeAtomically(file, PlanFile.write(plan))
        val written = (readPlan(file) as? Reading.Good)?.plan
        if (written == null || !written.sameContent(plan)) throw IOException("${file.name} did not hold what was written")
    }

    /** Moves a damaged file out of the way. Throws when it can't: then nothing may be written in its place. */
    private fun setAside(file: File) {
        if (file.exists()) files.move(file, unusedFile(damagedFolder, file.nameWithoutExtension))
    }

    private fun unusedFile(folder: File, name: String): File {
        val stamp = now().toEpochMilli()
        return generateSequence(0) { it + 1 }.map { File(folder, "$name-${stamp + it}.json") }.first { !it.exists() }
    }

    private fun replaced(): List<ReplacedPlan> = replacedFolder.listFiles().orEmpty()
        .mapNotNull { file ->
            val at = file.nameWithoutExtension.substringAfterLast('-').toLongOrNull() ?: return@mapNotNull null
            if (file.extension != "json") return@mapNotNull null
            (readPlan(file) as? Reading.Good)?.let { ReplacedPlan(file.name, Instant.ofEpochMilli(at), it.plan) }
        }
        .sortedByDescending { it.replacedAt }

    private sealed interface Reading {
        data object None : Reading
        data object Bad : Reading
        data class Good(val plan: Plan) : Reading
    }

    private fun readPlan(file: File): Reading {
        val bytes = try {
            files.read(file) ?: return Reading.None
        } catch (_: IOException) {
            return Reading.Bad
        }
        return (PlanFile.read(bytes) as? PlanFile.Reading.Valid)?.let { Reading.Good(it.plan) } ?: Reading.Bad
    }

    private fun Plan.withSection(section: PlanSection, lines: List<PlanItem>): Plan =
        copy(items = PlanSection.entries.flatMap { if (it == section) lines else items(it) })
}
