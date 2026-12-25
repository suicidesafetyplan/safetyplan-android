package com.moodtools.safetyplan.core.plan

import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** The plan's lists, in the order shown. "Other" is free text ([Plan.other]), not a list. */
enum class PlanSection(val id: String) {
    WARNING_SIGNS("warningSigns"),
    COPING("coping"),
    REASONS_TO_LIVE("reasonsToLive"),
    CONTACTS("contacts"),
    PLACES("places"),
    ENVIRONMENT("environment");

    companion object {
        fun of(id: String): PlanSection? = entries.firstOrNull { it.id == id }
    }
}

/**
 * One line of the plan. A contact with no name has an empty [text]; one with no number has a null [phone].
 * [phone] is kept exactly as written: only `PhoneLink` cleans it, when it is dialed.
 */
data class PlanItem(
    val section: PlanSection,
    val text: String,
    val phone: String? = null,
    val id: String = newId(),
) {
    /** Nothing to keep: no text and no number. */
    val isBlank: Boolean get() = text.isBlank() && phone.isNullOrBlank()

    /** Trimmed, a blank number as none, and text that survives being saved. */
    fun cleaned(): PlanItem = copy(
        text = text.trimmed(),
        phone = phone?.trimmed()?.takeIf { it.isNotEmpty() },
    )

    companion object {
        fun newId(): String = UUID.randomUUID().toString().uppercase(Locale.ROOT)
    }
}

/** The whole plan, as saved and as exported. The order of [items] is the order shown. */
data class Plan(
    val items: List<PlanItem> = emptyList(),
    val other: String = "",
    val updated: Instant = Instant.EPOCH,
) {
    val isEmpty: Boolean get() = items.isEmpty() && other.isBlank()

    /** Entries as the person counts them: every line, and Other when it says something. */
    val entryCount: Int get() = items.size + if (other.isBlank()) 0 else 1

    fun items(section: PlanSection): List<PlanItem> = items.filter { it.section == section }

    /** The same words in the same order, whatever the ids and the date. */
    fun sameContent(plan: Plan): Boolean =
        other == plan.other && items.map { Triple(it.section, it.text, it.phone) } == plan.items.map { Triple(it.section, it.text, it.phone) }

    /** Cleaned lines, no blank ones, and no id used twice. */
    fun cleaned(): Plan {
        val seen = mutableSetOf<String>()
        return copy(
            items = items.map { it.cleaned() }.filterNot { it.isBlank }.map { if (seen.add(it.id)) it else it.copy(id = PlanItem.newId().also(seen::add)) },
            other = if (other.isBlank()) "" else other.wellFormed(),
        )
    }
}

/** Half of an emoji can't be written as UTF-8; it becomes U+FFFD here so what is saved is what is in memory. */
internal fun String.wellFormed(): String {
    if (none { it.isSurrogate() }) return this
    return buildString(length) {
        var index = 0
        while (index < this@wellFormed.length) {
            val c = this@wellFormed[index]
            val next = this@wellFormed.getOrNull(index + 1)
            if (c.isHighSurrogate() && next?.isLowSurrogate() == true) {
                append(c).append(next)
                index += 2
            } else {
                append(if (c.isSurrogate()) '\uFFFD' else c)
                index += 1
            }
        }
    }
}

private fun String.trimmed(): String = wellFormed().trim()

/** Text as compared when looking for duplicates: trimmed, with accents in one form. Case counts. */
internal fun String.comparable(): String = Normalizer.normalize(trim(), Normalizer.Form.NFC)
