package com.moodtools.safetyplan.core.legacy

import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanMerge
import com.moodtools.safetyplan.core.plan.PlanProblem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.plan.SaveResult
import com.moodtools.safetyplan.core.plan.comparable
import com.moodtools.safetyplan.core.storage.FileSystem
import com.moodtools.safetyplan.core.storage.JsonStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest

/** How the import from 1.x went at this launch. */
sealed interface LegacyImport {
    /** Nothing to do: a new person, or it succeeded before. */
    data object NothingToDo : LegacyImport

    /** Everything is in the plan now, checked. */
    data class Imported(val added: Int) : LegacyImport

    /**
     * Part of the old plan could not be read or saved. Nothing was deleted, and it is tried again at the next
     * launch. [readable] is what could be read: when [isSaved] is false it is not in the plan, so show it.
     */
    data class Incomplete(val readable: Plan, val isSaved: Boolean) : LegacyImport
}

/**
 * Brings the plan over from 1.x. Runs at every launch until it has succeeded, because Android's backup can put
 * old data on a new phone. The old data is only ever read.
 *
 * It adds to whatever plan is there, skipping what is already in it, so a launch that was cut short, a second
 * launch, or things written after a failed one can neither lose nor double anything.
 */
class LegacyImporter(
    private val source: LegacySource,
    private val store: PlanStore,
    folder: File,
    private val labels: () -> LegacyLabels,
    files: FileSystem = FileSystem.real,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    @Serializable
    internal data class Record(
        val isDone: Boolean = false,
        /** What was in a damaged file, already added to the plan: not added again, or deleted lines would return. */
        val partlyImported: String? = null,
    )

    private val record = JsonStore(File(folder, "import.json"), Record.serializer(), Record(), files, io)
    private val lock = Mutex()

    suspend fun run(): LegacyImport = withContext(io + NonCancellable) { lock.withLock { import() } }

    private suspend fun import(): LegacyImport {
        val planIsLost = store.load().problem == PlanProblem.Unreadable
        if (record.value.value.isDone && !planIsLost) return LegacyImport.NothingToDo

        val data = source.read()
        val old = LegacyPlan.read(data, labels())
        val isComplete = !data.isDamaged && LegacyPlan.counts(data).all { (section, count) -> isRight(section, old.items(section).size, count) }
        if (old.isEmpty) return if (isComplete) LegacyImport.NothingToDo else LegacyImport.Incomplete(old, isSaved = false)

        // With the same labels in every language, so changing it isn't taken for other data.
        val print = fingerprint(LegacyPlan.read(data, LegacyLabels("therapist", "psychiatrist")))
        if (!isComplete && !planIsLost && record.value.value.partlyImported == print) return LegacyImport.NothingToDo

        val before = store.state.value.plan
        // The oldest contacts' labels are in the app's language, which may have changed since a first try.
        val incoming = old.copy(items = old.items.filterNot { isLabelled(it) && before.items.any { there -> LegacyPlan.hasNumber(there, it.phone.orEmpty()) } })
        val (result, added) = store.addAll(incoming)
        if (result is SaveResult.Failed || !holds(store.state.value.plan, incoming, before, added)) {
            return LegacyImport.Incomplete(old, isSaved = false)
        }
        // The plan is on the disk and was read back (PlanStore). If this last note can't be written, the next
        // launch adds nothing new.
        if (!isComplete) {
            record.update { it.copy(partlyImported = print) }
            return LegacyImport.Incomplete(old, isSaved = true)
        }
        record.update { Record(isDone = true) }
        return LegacyImport.Imported(added)
    }

    private fun isRight(section: PlanSection, read: Int, saved: Int): Boolean =
        if (section == PlanSection.CONTACTS) read >= saved else read == saved

    /** Everything old is in the plan, everything that was there still is, and the numbers add up. */
    private fun holds(plan: Plan, old: Plan, before: Plan, added: Int): Boolean {
        val grewOther = plan.other != before.other
        return old.items.all { item -> plan.items.any { PlanMerge.covers(it, item) } } &&
            plan.other.comparable().contains(old.other.comparable()) &&
            plan.items.take(before.items.size) == before.items &&
            plan.items.size + (if (grewOther) 1 else 0) == before.items.size + added
    }

    private fun isLabelled(item: PlanItem): Boolean =
        item.section == PlanSection.CONTACTS && item.phone != null && labels().let { item.text == it.therapist || item.text == it.psychiatrist }

    private fun fingerprint(plan: Plan): String {
        val words = plan.items.joinToString("\u0000") { "${it.section.id}\u0001${it.text}\u0001${it.phone.orEmpty()}" } + "\u0000" + plan.other
        return MessageDigest.getInstance("SHA-256").digest(words.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
