package com.moodtools.safetyplan.core.plan

import com.moodtools.safetyplan.core.phone.PhoneLink

/**
 * Adding one plan to another: an import with "Add to my plan", and the old app's data when the person has
 * already written something. Nothing in the existing plan changes or moves; new lines go after it. The same
 * rules as on iPhone.
 */
object PlanMerge {
    data class Result(
        val plan: Plan,
        /** Entries added (lines, and Other when it grew). */
        val added: Int,
    )

    fun add(existing: Plan, incoming: Plan): Result {
        val clean = incoming.cleaned()
        val ids = existing.items.mapTo(mutableSetOf()) { it.id }
        // Compared with what was there before, not with each other: a list that really says something twice keeps both.
        val new = clean.items
            .filter { item -> existing.items.none { covers(it, item) } }
            .map { if (ids.add(it.id)) it else it.copy(id = PlanItem.newId().also(ids::add)) }
        val other = mergeOther(existing.other, clean.other)
        return Result(
            existing.copy(items = existing.items + new, other = other),
            new.size + if (other != existing.other) 1 else 0,
        )
    }

    /** Everything [incoming] says is already in [existing]. */
    fun covers(existing: PlanItem, incoming: PlanItem): Boolean {
        if (existing.section != incoming.section) return false
        val sameText = existing.text.comparable() == incoming.text.comparable()
        if (incoming.section != PlanSection.CONTACTS) return sameText
        val hasName = incoming.text.isNotBlank()
        val hasNumber = !incoming.phone.isNullOrBlank()
        return (!hasName || sameText) && (!hasNumber || sameNumber(existing.phone, incoming.phone))
    }

    /** The same number however it is written; ones that can't be dialed are compared as text. */
    private fun sameNumber(a: String?, b: String?): Boolean = when {
        a.isNullOrBlank() || b.isNullOrBlank() -> a.isNullOrBlank() && b.isNullOrBlank()
        PhoneLink.isSame(a, b) -> true
        else -> a.comparable() == b.comparable()
    }

    private fun mergeOther(existing: String, incoming: String): String = when {
        incoming.isBlank() -> existing
        existing.isBlank() -> incoming
        existing.comparable().contains(incoming.comparable()) -> existing
        else -> existing.trimEnd() + "\n\n" + incoming.trim()
    }
}
