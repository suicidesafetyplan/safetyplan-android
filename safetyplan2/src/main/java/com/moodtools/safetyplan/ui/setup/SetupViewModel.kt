package com.moodtools.safetyplan.ui.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.settings.SettingsStore
import com.moodtools.safetyplan.core.settings.SetupStatus
import com.moodtools.safetyplan.ui.plan.SectionInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Setting up a plan: a first screen, a step for each of the seven sections, and a last screen. Nothing is required.
 * What is added goes into the plan at once; what is still being typed is kept as a draft ([SetupDrafts]).
 *
 * @param scope outlives the screen, so what was typed is always saved.
 */
class SetupViewModel(
    private val store: PlanStore,
    private val drafts: DraftStore,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) : ViewModel() {
    /** [FIRST], a section's step from 1, or [LAST]. */
    var step by mutableIntStateOf(FIRST)
        private set

    /** In the step's field: a new line, a contact's name, or all of Other. */
    var typedText by mutableStateOf("")
        private set
    var typedPhone by mutableStateOf("")
        private set

    var saveFailed by mutableStateOf(false)
        private set

    /** The section of this step. Null on the first and last screens. */
    val info: SectionInfo? get() = SectionInfo.entries.getOrNull(step - 1)

    private var openedOther = ""
    private var isMoving = false
    @Volatile private var hasLeft = false
    private val lock = Mutex()
    private val typing = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch { for (change in typing) keepDraft() }
        val saved = settings.settings.value
        open(
            when (saved.setup) {
                SetupStatus.NOT_STARTED -> FIRST
                SetupStatus.SKIPPED -> 1
                SetupStatus.IN_PROGRESS -> (saved.setupStep + 1).coerceIn(1, LAST - 1)
                SetupStatus.DONE -> LAST
            },
        )
    }

    /** Something is typed that isn't in the plan yet. */
    val hasTyped: Boolean get() = if (info == SectionInfo.OTHER) typedText != openedOther else typedText.isNotBlank() || typedPhone.isNotBlank()

    /** An entry or a contact is typed and not in the plan yet. Other has no Add: all of it is one text. */
    val canAdd: Boolean get() = info != SectionInfo.OTHER && hasTyped

    fun type(text: String? = null, phone: String? = null) {
        if (text != null) typedText = text
        if (phone != null) typedPhone = phone
        typing.trySend(Unit)
    }

    /** Puts what is typed on the list. */
    fun addTyped() {
        viewModelScope.launch { commit() }
    }

    fun addExample(text: String) = add(text, null)

    fun add(text: String, phone: String?) {
        val section = info?.section ?: return
        viewModelScope.launch {
            val isThere = store.state.value.plan.items(section).any { it.text == text && it.phone == phone }
            if (!isThere && !store.add(PlanItem(section, text, phone)).isSaved) saveFailed = true
        }
    }

    fun remove(item: PlanItem) {
        viewModelScope.launch { if (!store.delete(item.id).isSaved) saveFailed = true }
    }

    fun next() = move(1)
    fun back() = move(-1)

    /** Closes setup, wherever it is. What was typed is in the plan, or stays a draft when it can't be saved. */
    fun leave() {
        val status = settings.settings.value.setup
        if (status == SetupStatus.NOT_STARTED) scope.launch { settings.update { it.copy(setup = SetupStatus.SKIPPED) } }
        val left = info ?: return
        val draft = draft().takeIf { hasTyped }
        hasLeft = true
        scope.launch {
            lock.withLock {
                val key = SetupDrafts.key(left)
                if (draft == null || SetupDrafts.add(left, draft, store)) drafts.clear(key) else drafts.set(key, draft)
            }
        }
    }

    /** A plan was imported on the first screen: there is nothing left to set up. */
    fun imported() {
        scope.launch { settings.update { it.copy(setup = SetupStatus.DONE) } }
    }

    fun dismissSaveFailed() {
        saveFailed = false
    }

    override fun onCleared() {
        typing.close() // What is still waiting is kept first.
    }

    /** Stays on the step, with the words still in the field, when they can't be saved. */
    private fun move(by: Int) {
        if (isMoving) return
        isMoving = true
        viewModelScope.launch {
            if (commit()) open((step + by).coerceIn(FIRST, LAST))
            isMoving = false
        }
    }

    private fun open(to: Int) {
        step = to
        val draft = info?.let { drafts.get(SetupDrafts.key(it)) }
        openedOther = draft?.openedOther ?: store.state.value.plan.other
        typedText = draft?.typedText ?: if (info == SectionInfo.OTHER) openedOther else ""
        typedPhone = draft?.typedPhone.orEmpty()
        val status = when (to) {
            FIRST -> return
            LAST -> SetupStatus.DONE
            else -> SetupStatus.IN_PROGRESS
        }
        scope.launch {
            // Finished once is finished: going back from the last screen doesn't bring the row on Plan back.
            settings.update { if (it.setup == SetupStatus.DONE) it else it.copy(setup = status, setupStep = (to - 1).coerceAtMost(LAST - 2)) }
        }
    }

    private suspend fun commit(): Boolean {
        val info = info ?: return true
        if (!hasTyped) return true
        val draft = draft()
        if (info != SectionInfo.OTHER) {
            // At once, not when it is saved: someone typing on after Enter is already writing the next line.
            typedText = ""
            typedPhone = ""
        }
        // On its own scope, so leaving the screen doesn't stop it halfway.
        val isSaved = scope.async {
            lock.withLock { SetupDrafts.add(info, draft, store).also { if (!it) drafts.set(SetupDrafts.key(info), draft) } }
        }.await()
        if (!isSaved) {
            if (info != SectionInfo.OTHER) {
                typedText = listOf(draft.typedText, typedText).filter { it.isNotEmpty() }.joinToString("\n")
                typedPhone = draft.typedPhone + typedPhone
            }
            saveFailed = true
            typing.trySend(Unit)
            return false
        }
        if (info == SectionInfo.OTHER) openedOther = store.state.value.plan.other
        scope.launch { keepDraft(info) }
        return true
    }

    private fun draft() = Draft(typedText = typedText, typedPhone = typedPhone, openedOther = openedOther)

    private suspend fun keepDraft(shown: SectionInfo? = info) {
        if (shown == null) return
        lock.withLock {
            if (hasLeft) return // [leave] has the last word.
            val key = SetupDrafts.key(shown)
            if (shown == info && hasTyped) drafts.set(key, draft()) else drafts.clear(key)
        }
    }

    companion object {
        const val FIRST = 0
        val LAST = SectionInfo.entries.size + 1
    }
}
