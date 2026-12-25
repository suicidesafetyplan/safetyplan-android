package com.moodtools.safetyplan.ui.setup

import com.moodtools.safetyplan.core.plan.Draft
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.ui.plan.SectionInfo

/**
 * What is typed in a step of setup but not added yet. Leaving the step puts it in the plan. When the app is closed
 * before that, [addToPlan] does at the next launch, so it is never only in a place nobody looks.
 */
object SetupDrafts {
    private const val PREFIX = "setup/"

    fun key(info: SectionInfo): String = PREFIX + info.id

    suspend fun addToPlan(plan: PlanStore, drafts: DraftStore) {
        for ((key, draft) in drafts.drafts.value) {
            val info = SectionInfo.of(key.removePrefix(PREFIX))?.takeIf { key.startsWith(PREFIX) } ?: continue
            if (add(info, draft, plan)) drafts.clear(key)
        }
    }

    /** False when it could not be saved. */
    suspend fun add(info: SectionInfo, draft: Draft, plan: PlanStore): Boolean {
        val now = plan.state.value.plan
        if (info.section == null) {
            val text = when {
                now.other == draft.openedOther || now.other == draft.typedText -> draft.typedText
                draft.typedText in now.other -> now.other
                else -> now.other.trimEnd() + "\n\n" + draft.typedText // Other was changed elsewhere meanwhile: keep both.
            }
            return text == now.other || plan.setOther(text).isSaved
        }
        val item = PlanItem(info.section, draft.typedText, draft.typedPhone.takeIf { info.section == PlanSection.CONTACTS }).cleaned()
        // The app may have closed after adding it and before forgetting the draft.
        val isThere = now.items(info.section).any { it.text == item.text && it.phone == item.phone }
        return item.isBlank || isThere || plan.add(item).isSaved
    }
}
