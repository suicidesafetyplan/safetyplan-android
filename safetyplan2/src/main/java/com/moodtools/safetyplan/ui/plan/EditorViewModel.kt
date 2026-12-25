package com.moodtools.safetyplan.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.DraftLine
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * One section open for editing. Nothing reaches the plan until [save]; until then every change is kept as a
 * draft, so a call or a closed app loses nothing. [cancel] throws the draft away.
 *
 * @param scope outlives the screen, so the last keystroke and a Save always finish.
 * @param ready returns when the plan has been read.
 */
class EditorViewModel(
    val info: SectionInfo,
    startsTyping: Boolean,
    private val store: PlanStore,
    private val drafts: DraftStore,
    private val scope: CoroutineScope,
    private val ready: suspend () -> Unit,
) : ViewModel() {
    /** False until the plan and any draft have been read. */
    var isReady by mutableStateOf(false)
        private set

    /** The lines on screen, blank ones too. Unused for Other. */
    val lines = mutableStateListOf<DraftLine>()

    var other by mutableStateOf("")
        private set

    /** What is shown was typed earlier and never saved. */
    var isRestored by mutableStateOf(false)
        private set

    /** The line to put the cursor in, once. */
    var focusId by mutableStateOf<String?>(null)
        private set

    var isSaving by mutableStateOf(false)
        private set
    var saveFailed by mutableStateOf(false)
        private set

    /** Saved or cancelled: close the screen. */
    var end by mutableStateOf<End?>(null)
        private set

    enum class End { SAVED, CANCELLED }

    private var opened = Draft()
    private val pending = Channel<Draft>(Channel.CONFLATED)
    private val writer = scope.launch {
        for (draft in pending) if (says(draft) == says(opened)) drafts.clear(info.id) else drafts.set(info.id, draft)
    }

    init {
        viewModelScope.launch {
            ready()
            val plan = store.state.value.plan
            val saved = info.section?.let { plan.items(it) }.orEmpty().map { DraftLine(it.id, it.text, it.phone.orEmpty()) }
            opened = Draft(lines = saved, other = plan.other, openedIds = saved.map { it.id }, openedOther = plan.other)
            val draft = drafts.get(info.id)
            isRestored = draft != null
            lines += draft?.lines ?: saved
            other = draft?.other ?: plan.other
            if (draft != null) opened = opened.copy(openedIds = draft.openedIds, openedOther = draft.openedOther)
            if (info.section != null && lines.isEmpty()) lines += newLine()
            if (startsTyping) focusId = lines.lastOrNull { it.isBlank }?.id
            isReady = true
        }
    }

    /** Something would be lost by leaving. */
    val hasChanges: Boolean get() = isReady && says(current()) != says(opened)

    fun type(id: String, text: String? = null, phone: String? = null) {
        val index = lines.indexOfFirst { it.id == id }
        if (index < 0) return
        val line = lines[index]
        lines[index] = line.copy(text = text ?: line.text, phone = phone ?: line.phone)
        changed()
    }

    fun typeOther(text: String) {
        other = text
        changed()
    }

    /** A new blank line, or the blank one that is already last. */
    fun addLine() {
        val last = lines.lastOrNull()?.takeIf { it.isBlank } ?: newLine().also { lines += it }
        focusId = last.id
        changed()
    }

    /** An example, or a person from the phone's contacts: into a blank line if there is one, else at the end. */
    fun add(text: String, phone: String = "") {
        viewModelScope.launch {
            ready() // The contact picker can answer before the plan is read, when the app was closed meanwhile.
            val blank = lines.indexOfFirst { it.isBlank }
            if (blank >= 0) lines[blank] = lines[blank].copy(text = text, phone = phone) else lines += newLine().copy(text = text, phone = phone)
            changed()
        }
    }

    /** Enter on a line: on to the next one, or a new one. False when there is nowhere to go. */
    fun next(id: String): Boolean {
        val index = lines.indexOfFirst { it.id == id }
        when {
            index in 0 until lines.lastIndex -> focusId = lines[index + 1].id
            index >= 0 && !lines[index].isBlank -> addLine()
            else -> return false
        }
        return true
    }

    fun focused() {
        focusId = null
    }

    /** @param goesOn put the cursor in a line beside it, for someone without a finger on the screen. */
    fun remove(id: String, goesOn: Boolean = false) {
        val index = lines.indexOfFirst { it.id == id }
        if (goesOn) focusId = (lines.getOrNull(index + 1) ?: lines.getOrNull(index - 1))?.id
        lines.removeAll { it.id == id }
        changed()
    }

    /** Backspace in an empty line: takes it out and goes to the end of the one before. */
    fun removeBackwards(id: String) {
        val index = lines.indexOfFirst { it.id == id }
        if (index <= 0) return
        focusId = lines[index - 1].id
        remove(id)
    }

    /** Moves a line by [steps] places, down when positive. False when it can't. */
    fun move(id: String, steps: Int): Boolean {
        val from = lines.indexOfFirst { it.id == id }
        val to = from + steps
        if (from < 0 || to !in lines.indices) return false
        lines.add(to, lines.removeAt(from))
        changed()
        return true
    }

    fun save() {
        if (isSaving || !isReady) return
        isSaving = true
        val edited = current()
        scope.launch {
            val now = store.state.value.plan
            val result = if (info.section == null) store.setOther(other(edited, now)) else store.setSection(info.section, items(edited, now))
            if (result.isSaved) {
                forget()
                end = End.SAVED
            } else {
                saveFailed = true
            }
            isSaving = false
        }
    }

    fun dismissSaveFailed() {
        saveFailed = false
    }

    fun cancel() {
        if (isSaving) return
        scope.launch {
            forget()
            end = End.CANCELLED
        }
    }

    override fun onCleared() {
        pending.close() // What is still waiting is written first.
    }

    private suspend fun forget() {
        writer.cancelAndJoin()
        drafts.clear(info.id)
    }

    private fun changed() {
        pending.trySend(current())
    }

    private fun current() = opened.copy(lines = lines.toList(), other = other)

    /** What a draft would put in the plan, to see whether anything changed. */
    private fun says(draft: Draft): Any =
        if (info.section == null) draft.other else draft.lines.filterNot { it.isBlank }.map { Triple(it.id, it.text.trim(), it.phone.trim()) }

    private fun items(edited: Draft, now: Plan): List<PlanItem> {
        val section = checkNotNull(info.section)
        val known = edited.openedIds.toSet() + edited.lines.map { it.id }
        return edited.lines.map { PlanItem(section, it.text, it.phone, it.id) } + now.items(section).filterNot { it.id in known }
    }

    private fun other(edited: Draft, now: Plan): String {
        val added = when {
            now.other == edited.openedOther -> ""
            now.other.startsWith(edited.openedOther) -> now.other.removePrefix(edited.openedOther).trim()
            else -> now.other.trim()
        }
        return if (added.isEmpty() || added in edited.other) edited.other else listOf(edited.other.trimEnd(), added).filter { it.isNotEmpty() }.joinToString("\n\n")
    }

    private fun newLine() = DraftLine(PlanItem.newId())
}

internal val DraftLine.isBlank: Boolean get() = text.isBlank() && phone.isBlank()
