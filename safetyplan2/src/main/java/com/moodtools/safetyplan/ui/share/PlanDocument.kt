package com.moodtools.safetyplan.ui.share

import android.content.Context
import android.text.TextUtils
import android.view.View
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CrisisLine
import com.moodtools.safetyplan.core.crisis.CrisisResolution
import com.moodtools.safetyplan.core.crisis.EmergencyNumber
import com.moodtools.safetyplan.core.crisis.EmergencyService
import com.moodtools.safetyplan.core.crisis.LineKind
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.ui.components.countryName
import com.moodtools.safetyplan.ui.components.inOnePiece
import com.moodtools.safetyplan.ui.components.leftToRight
import com.moodtools.safetyplan.ui.crisis.CrisisWords
import com.moodtools.safetyplan.ui.plan.SectionInfo
import java.text.Bidi
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The plan as other people read it: the same words for the shared text and the PDF, in the language of the app. */
data class PlanDocument(
    val title: String,
    val updated: String?,
    val sections: List<Part>,
    /** The emergency number and crisis line of the country in use. Null when no country is known. */
    val crisis: Part?,
    /** Shown under a section with nothing in it. */
    val emptyText: String,
    val locale: Locale,
) {
    /** @property isList each line with a bullet; Other is one text without. */
    data class Part(val title: String, val lines: List<String>, val isList: Boolean = true)

    val isRightToLeft: Boolean get() = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL

    /** "Share as text". */
    fun asText(): String = buildString {
        appendLine(title)
        if (updated != null) appendLine(updated)
        for (part in sections + listOfNotNull(crisis)) {
            appendLine()
            appendLine(part.title)
            if (part.lines.isEmpty()) appendLine(emptyText)
            for (line in part.lines) appendLine(if (part.isList) "• $line" else line)
        }
    }.trimEnd()

    companion object {
        /** @param context the app's own language: its strings and its locale. */
        fun of(context: Context, plan: Plan, crisis: CrisisResolution): PlanDocument {
            val locale = context.resources.configuration.locales[0]
            val writer = Writer(context, locale)
            return PlanDocument(
                title = context.getString(R.string.pdf_title),
                updated = plan.updated.takeIf { it > Instant.EPOCH }?.let { context.getString(R.string.pdf_updated, writer.date(it)) },
                sections = SectionInfo.entries.map { info -> Part(context.getString(info.title), writer.lines(info, plan), isList = info.section != null) },
                crisis = crisis.region?.let { writer.crisis(it, crisis) },
                emptyText = context.getString(R.string.pdf_emptySection),
                locale = locale,
            )
        }
    }

    private class Writer(private val context: Context, private val locale: Locale) {
        private val words = CrisisWords(context)
        private val isRightToLeft = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL

        fun date(instant: Instant): String =
            DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(instant.atZone(ZoneId.systemDefault()))

        fun lines(info: SectionInfo, plan: Plan): List<String> = when (info.section) {
            null -> listOf(plan.other).filter { it.isNotBlank() }
            PlanSection.CONTACTS -> plan.items(info.section).map(::contact)
            else -> plan.items(info.section).map { it.text }
        }

        private fun contact(item: PlanItem): String = listOfNotNull(item.text.ifBlank { null }, item.phone?.let { number(it, beside = item.text) }).joinToString(" ")

        /**
         * Beside right-to-left words, "+44 20 7946" would read "7946 20 44+" without invisible marks. Elsewhere
         * there are none, so a number copied from the text is just the number.
         */
        private fun number(text: String, beside: String = ""): String {
            val needsMarks = isRightToLeft || Bidi.requiresBidi(beside.toCharArray(), 0, beside.length)
            return if (needsMarks) leftToRight(text) else text
        }

        fun crisis(region: String, crisis: CrisisResolution): Part {
            val country = countryName(region, locale)
            val lines = buildList {
                if (crisis.emergency.isEmpty()) add(context.getString(R.string.crisis_noEmergencyNumber, country))
                addAll(crisis.emergency.map(::emergency))
                addAll(listOfNotNull(crisis.mainLine, crisis.textLine).map(::line))
                if (crisis.showsFindAHelpline) {
                    addAll(crisis.otherLines.map(::line))
                    add("findahelpline.com")
                }
            }
            return Part(context.getString(R.string.pdf_crisisHeading, country), lines)
        }

        private fun emergency(emergency: EmergencyNumber): String {
            val service = words.service(emergency).takeIf { emergency.service != EmergencyService.ALL }
                ?: return context.getString(R.string.pdf_emergency, number(emergency.display))
            return service + ": " + number(emergency.display)
        }

        private fun line(line: CrisisLine): String {
            val display = number(line.display.orEmpty(), beside = line.name)
            val how = when (line.kind) {
                LineKind.CALL -> display
                LineKind.TEXT -> line.keyword?.let { context.getString(R.string.crisis_textKeyword, it, display) } ?: context.getString(R.string.crisis_text, display)
                LineKind.WHATSAPP ->
                    line.keyword?.let { context.getString(R.string.crisis_whatsappKeyword, it, display) } ?: context.getString(R.string.crisis_whatsapp, display)
                LineKind.WEB -> number(line.url.orEmpty().removePrefix("https://").removeSuffix("/"), beside = line.name)
            }
            val hours = if (line.isOpen24h == true) null else words.hours(line)
            val notes = listOfNotNull(words.audience(line), hours).joinToString(". ")
            return (if (isRightToLeft) inOnePiece(line.name) else line.name) + ": " + how + if (notes.isEmpty()) "" else " ($notes)"
        }
    }
}
