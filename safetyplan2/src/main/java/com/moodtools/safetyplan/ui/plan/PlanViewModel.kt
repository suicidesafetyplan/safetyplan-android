package com.moodtools.safetyplan.ui.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanState
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.settings.SettingsStore
import com.moodtools.safetyplan.core.settings.SetupStatus
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The Plan tab: small changes made on the list itself. Everything longer is in an editor. */
class PlanViewModel(private val store: PlanStore, private val drafts: DraftStore, private val settings: SettingsStore) : ViewModel() {
    val state: StateFlow<PlanState> get() = store.state

    /** A change on the list could not be saved. */
    var saveFailed by mutableStateOf(false)
        private set

    fun dismissSaveFailed() {
        saveFailed = false
    }

    fun add(section: PlanSection, text: String, phone: String? = null) {
        viewModelScope.launch {
            val item = PlanItem(section, text, phone)
            // Two quick taps on the same example add it once.
            val isThere = section != PlanSection.CONTACTS && store.state.value.plan.items(section).any { it.text == text }
            if (!isThere && !store.add(item).isSaved) saveFailed = true
        }
    }

    fun discardDraft(section: SectionInfo) {
        viewModelScope.launch { drafts.clear(section.id) }
    }

    /** Closes the setup row for good. */
    fun closeSetupRow() {
        viewModelScope.launch { settings.update { it.copy(setup = SetupStatus.DONE) } }
    }

    fun dismissProblem() {
        viewModelScope.launch { store.dismissProblem() }
    }
}
