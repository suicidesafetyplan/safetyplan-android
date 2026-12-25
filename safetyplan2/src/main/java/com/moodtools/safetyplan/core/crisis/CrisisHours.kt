package com.moodtools.safetyplan.core.crisis

import android.icu.text.DateFormatSymbols
import java.util.Locale

/** [CrisisLine.hours] for the screen: "Mon–Fri 08:00–20:00, Sat 08:00–16:00" with the reader's own day names. */
object CrisisHours {
    /** Text that isn't days and times in the file's format comes back unchanged. */
    fun display(hours: String, locale: Locale): String {
        if (!FORMAT.matches(hours)) return hours
        // Sunday first, after an empty one.
        val names = DateFormatSymbols.getInstance(locale).getWeekdays(DateFormatSymbols.STANDALONE, DateFormatSymbols.ABBREVIATED)
        val translated = DAY.replace(hours) { match -> names.getOrNull(DAYS.indexOf(match.value) + 1)?.takeIf { it.isNotBlank() } ?: match.value }
        if (!isRightToLeft(locale)) return translated
        // In right-to-left text "09:00–24:00" would read "24:00–09:00" without these marks (LRI … PDI).
        return TIMES.replace(translated) { "\u2066${it.value}\u2069" }
    }

    private fun isRightToLeft(locale: Locale) =
        android.text.TextUtils.getLayoutDirectionFromLocale(locale) == android.view.View.LAYOUT_DIRECTION_RTL

    private val DAYS = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    private val DAY = Regex(DAYS.joinToString("|"))
    private val TIMES = Regex("\\d{2}:\\d{2}(–\\d{2}:\\d{2})?")
    private val FORMAT = Regex("((${DAY.pattern}|\\d{2}:\\d{2})([–,;]? ?))+")
}
