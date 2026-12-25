package com.moodtools.safetyplan.core.legacy

import com.moodtools.safetyplan.core.phone.PhoneLink
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.plan.comparable

/** Names for the two oldest contacts, which were saved as numbers only: `contact_therapist`, `contact_psychiatrist`. */
data class LegacyLabels(val therapist: String, val psychiatrist: String)

/**
 * The old app's saved words as a plan. The keys are exactly those in the old Java code (`edit*.java`,
 * `FragmentA.java`, `FragmentB.java`). Slots can have gaps, and a blank string is an empty slot.
 */
object LegacyPlan {
    private const val SLOTS = 10

    /** The first reason to live was saved without a number. */
    private val lists: Map<PlanSection, List<String>> = mapOf(
        PlanSection.WARNING_SIGNS to slots("WARNINGSIGN"),
        PlanSection.COPING to slots("COPINGSTRATEGY"),
        PlanSection.REASONS_TO_LIVE to listOf("REASONTOLIVE") + slots("REASONTOLIVE").drop(1),
        PlanSection.PLACES to slots("DISTRACTIONPLACE"),
    )
    private val contactSlots: List<Pair<String, String>> = slots("NAME").zip(slots("NUMBER"))

    /** Named like numbers, but they held names. */
    private val oldestNames = slots("FRIENDSFAMILYNUMBER")

    fun read(data: LegacyData, labels: LegacyLabels): Plan {
        val saved = data.safetyPlan
        val lines = lists.flatMap { (section, keys) -> keys.mapNotNull { key -> saved.words(key)?.let { PlanItem(section, it) } } }
        val contacts = contactSlots.mapNotNull { (name, number) ->
            PlanItem(PlanSection.CONTACTS, saved.words(name).orEmpty(), saved.words(number)).takeUnless { it.isBlank }
        }.toMutableList()
        for (name in oldestNames.mapNotNull { data.friendsFamily.words(it) }) {
            if (contacts.none { it.text.comparable() == name.comparable() }) contacts += PlanItem(PlanSection.CONTACTS, name)
        }
        for ((key, label) in listOf("COUNSELORNUMBER" to labels.therapist, "PSYCHIATRISTNUMBER" to labels.psychiatrist)) {
            val number = data.phoneNumbers.words(key) ?: continue
            if (contacts.none { hasNumber(it, number) }) contacts += PlanItem(PlanSection.CONTACTS, label, number)
        }
        return Plan(
            items = PlanSection.entries.flatMap { section -> if (section == PlanSection.CONTACTS) contacts else lines.filter { it.section == section } },
            other = saved.words("EXTRANOTE").orEmpty(),
        ).cleaned()
    }

    /**
     * How many entries each list of the `SafetyPlan` file has, counted from the saved values and not from
     * [read]'s answer, to check it by. Contacts are the least there can be: the oldest ones come on top.
     */
    fun counts(data: LegacyData): Map<PlanSection, Int> {
        fun filled(key: String) = !data.safetyPlan[key].isNullOrBlank()
        return lists.mapValues { (_, keys) -> keys.count(::filled) } +
            (PlanSection.CONTACTS to contactSlots.count { (name, number) -> filled(name) || filled(number) })
    }

    fun hasNumber(contact: PlanItem, number: String): Boolean {
        val phone = contact.phone ?: return false
        return PhoneLink.isSame(phone, number) || phone.comparable() == number.comparable()
    }

    private fun slots(name: String): List<String> = (1..SLOTS).map { "$name$it" }

    private fun Map<String, String>.words(key: String): String? = this[key]?.trim()?.takeIf { it.isNotEmpty() }
}
