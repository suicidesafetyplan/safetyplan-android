package com.moodtools.safetyplan.ui.share

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.ui.plan.SectionInfo
import com.moodtools.safetyplan.ui.plan.isBlank
import kotlinx.coroutines.launch

/**
 * Bringing in a plan from a file, wherever it was opened: the share screen, setup, or another app. The file is
 * read and checked first, then the person decides. A bad file changes nothing.
 */
class ImportViewModel(private val store: PlanStore, private val drafts: DraftStore, private val ready: suspend () -> Unit) : ViewModel() {
    sealed interface Step {
        /** Nothing written yet: import it or not. */
        data class Confirm(val plan: Plan) : Step

        /** There is a plan: add to it, replace it, or neither. */
        data class Choose(val plan: Plan) : Step

        /** Not a plan, or damaged. */
        data object BadFile : Step
        data object NewerFile : Step
        data object EmptyFile : Step

        /** The disk is full. Nothing changed. */
        data object NotSaved : Step

        data class Done(val outcome: Outcome) : Step
    }

    sealed interface Outcome {
        data object Imported : Outcome
        data class Added(val count: Int) : Outcome
        data object NothingNew : Outcome
        data object Replaced : Outcome
    }

    /** What to show. Null when no import is going on. */
    var step by mutableStateOf<Step?>(null)
        private set

    /** How many plans came in, for setup, which an import ends. */
    var imports by mutableIntStateOf(0)
        private set

    /** @param read the file's bytes, or null when it can't be read. */
    fun open(read: suspend () -> ByteArray?) {
        viewModelScope.launch {
            ready()
            step = when (val reading = read()?.let(PlanFile::readImport)) {
                is PlanFile.Reading.Valid -> when {
                    reading.plan.isEmpty -> Step.EmptyFile
                    store.state.value.plan.isEmpty -> Step.Confirm(reading.plan)
                    else -> Step.Choose(reading.plan)
                }
                PlanFile.Reading.NewerVersion -> Step.NewerFile
                PlanFile.Reading.Damaged, PlanFile.Reading.NotAPlan, null -> Step.BadFile
            }
        }
    }

    /** The answer to [Step.Confirm]. */
    fun import() = answer { plan -> store.addAll(plan).let { (saved, _) -> if (saved.isSaved) Outcome.Imported else null } }

    /** The answers to [Step.Choose]. */
    fun add() = answer { plan ->
        val (saved, count) = store.addAll(plan)
        if (!saved.isSaved) null else if (count == 0) Outcome.NothingNew else Outcome.Added(count)
    }

    /**
     * Unsaved changes belong to the plan that goes away. They are put away with it, so that no words are lost, and
     * so that a draft can't write the old plan's section over the new one.
     */
    fun replace() = answer { plan ->
        val words = unsavedWords()
        when {
            !words.isEmpty && !store.addAll(words).first.isSaved -> null
            !store.replaceWith(plan).isSaved -> null
            else -> {
                SectionInfo.entries.forEach { drafts.clear(it.id) }
                Outcome.Replaced
            }
        }
    }

    private fun unsavedWords(): Plan {
        val items = SectionInfo.entries.flatMap { info ->
            val lines = drafts.get(info.id)?.lines.orEmpty().filterNot { it.isBlank }
            info.section?.let { section -> lines.map { PlanItem(section, it.text, it.phone, it.id) } }.orEmpty()
        }
        return Plan(items, other = drafts.get(DraftStore.OTHER)?.other.orEmpty())
    }

    /** Cancel, or the message was read. */
    fun close() {
        step = null
    }

    private fun answer(change: suspend (Plan) -> Outcome?) {
        val plan = when (val asked = step) {
            is Step.Confirm -> asked.plan
            is Step.Choose -> asked.plan
            else -> return
        }
        step = null
        viewModelScope.launch {
            val outcome = change(plan)
            step = outcome?.let(Step::Done) ?: Step.NotSaved
            if (outcome != null) imports += 1
        }
    }
}
