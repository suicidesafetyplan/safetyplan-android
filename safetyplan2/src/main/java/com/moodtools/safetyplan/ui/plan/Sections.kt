package com.moodtools.safetyplan.ui.plan

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.PlanSection

/** The seven sections as shown, in the plan's fixed order: six lists, and Other. */
enum class SectionInfo(
    /** Null for Other, which is free text. */
    val section: PlanSection?,
    @StringRes val title: Int,
    @StringRes val question: Int,
    @DrawableRes val icon: Int,
    /** To tap in an empty section. Contacts and Other have none. */
    val examples: List<Int> = emptyList(),
) {
    WARNING_SIGNS(
        PlanSection.WARNING_SIGNS, R.string.section_warningSigns_title, R.string.section_warningSigns_question, R.drawable.ic_warning_signs,
        listOf(R.string.example_warningSigns_1, R.string.example_warningSigns_2, R.string.example_warningSigns_3, R.string.example_warningSigns_4),
    ),
    COPING(
        PlanSection.COPING, R.string.section_coping_title, R.string.section_coping_question, R.drawable.ic_coping,
        listOf(R.string.example_coping_1, R.string.example_coping_2, R.string.example_coping_3, R.string.example_coping_4),
    ),
    REASONS_TO_LIVE(
        PlanSection.REASONS_TO_LIVE, R.string.section_reasonsToLive_title, R.string.section_reasonsToLive_question, R.drawable.ic_reasons_to_live,
        listOf(R.string.example_reasonsToLive_1, R.string.example_reasonsToLive_2, R.string.example_reasonsToLive_3, R.string.example_reasonsToLive_4),
    ),
    CONTACTS(PlanSection.CONTACTS, R.string.section_contacts_title, R.string.section_contacts_question, R.drawable.ic_contacts),
    PLACES(
        PlanSection.PLACES, R.string.section_places_title, R.string.section_places_question, R.drawable.ic_places,
        listOf(R.string.example_places_1, R.string.example_places_2, R.string.example_places_3, R.string.example_places_4),
    ),
    ENVIRONMENT(
        PlanSection.ENVIRONMENT, R.string.section_environment_title, R.string.section_environment_question, R.drawable.ic_environment,
        listOf(R.string.example_environment_1, R.string.example_environment_2, R.string.example_environment_3, R.string.example_environment_4),
    ),
    OTHER(null, R.string.section_other_title, R.string.section_other_question, R.drawable.ic_other);

    /** The key of its draft, and its name in routes. */
    val id: String get() = section?.id ?: DraftStore.OTHER

    companion object {
        fun of(id: String): SectionInfo? = entries.firstOrNull { it.id == id }
    }
}
