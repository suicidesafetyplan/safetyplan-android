package com.moodtools.safetyplan.ui.crisis

import android.content.Context
import android.icu.text.ListFormatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CrisisEntry
import com.moodtools.safetyplan.core.crisis.CrisisHours
import com.moodtools.safetyplan.core.crisis.CrisisLine
import com.moodtools.safetyplan.core.crisis.CrisisResolution
import com.moodtools.safetyplan.core.crisis.EmergencyNumber
import com.moodtools.safetyplan.core.crisis.EmergencyService
import com.moodtools.safetyplan.core.crisis.LineAudience
import com.moodtools.safetyplan.core.crisis.LineKind
import com.moodtools.safetyplan.core.crisis.LineType
import com.moodtools.safetyplan.ui.components.countryName
import com.moodtools.safetyplan.ui.components.inOnePiece
import com.moodtools.safetyplan.ui.components.leftToRight
import java.util.Locale

/** What the hotline file's values are called in the language of the app. Names, numbers and keywords stay as they are. */
class CrisisWords(private val context: Context) {
    val locale: Locale = context.resources.configuration.locales[0]

    /** "Belgium", or "Belgium (French)" where a country has lines per language. */
    fun country(entry: CrisisEntry): String {
        val name = countryName(entry.region, locale)
        return entry.language?.let { context.getString(R.string.country_withLanguage, name, language(it) ?: it) } ?: name
    }

    /** The country in use, or null when it isn't known. */
    fun country(crisis: CrisisResolution): String? = crisis.entry?.let(::country) ?: crisis.region?.let { countryName(it, locale) }

    /** Which service answers, so a number for one of them is never taken for all. */
    fun service(emergency: EmergencyNumber): String? = when (emergency.service) {
        EmergencyService.ALL -> R.string.crisis_serviceAll
        EmergencyService.POLICE -> R.string.crisis_servicePolice
        EmergencyService.AMBULANCE -> R.string.crisis_serviceAmbulance
        EmergencyService.FIRE -> R.string.crisis_serviceFire
        null -> null
    }?.let(context::getString)

    /** The same for a number that reaches several (Japan's 119): "Ambulance, Fire department". */
    fun services(emergency: List<EmergencyNumber>): String? = emergency.mapNotNull(::service).distinct().ifEmpty { null }?.joinToString(", ")

    /** Who the line is for, when it isn't for everyone. */
    fun audience(line: CrisisLine): String? = when (line.audience) {
        LineAudience.YOUTH -> R.string.crisis_audienceYouth
        LineAudience.VETERANS -> R.string.crisis_audienceVeterans
        LineAudience.DEAF -> R.string.crisis_audienceDeaf
        LineAudience.LGBTQ -> R.string.crisis_audienceLgbtq
        null -> null
    }?.let(context::getString)

    /**
     * When the line answers, whether it is free, and its languages unless the reader's is the only one. The kind of
     * line comes first when it doesn't answer in the reader's language: its name says little to them then.
     */
    fun details(line: CrisisLine): String {
        val speaksReaders = line.languages.any { isReaders(it) }
        return listOfNotNull(
            type(line).takeUnless { speaksReaders },
            hours(line),
            if (line.isFree == true) context.getString(R.string.crisis_free) else null,
            languages(line).takeUnless { speaksReaders && line.languages.size == 1 },
        ).joinToString(" · ")
    }

    /** Null when not known. */
    fun hours(line: CrisisLine): String? =
        if (line.isOpen24h == true) context.getString(R.string.crisis_open24h) else line.hours?.let { context.getString(R.string.crisis_hours, CrisisHours.display(it, locale)) }

    private fun type(line: CrisisLine): String? = when (line.type) {
        LineType.SUICIDE -> R.string.crisis_typeSuicide
        LineType.MENTAL_HEALTH -> R.string.crisis_typeMentalHealth
        LineType.GENERAL -> R.string.crisis_typeGeneral
        null -> null
    }?.let(context::getString)

    private fun languages(line: CrisisLine): String? =
        line.languages.mapNotNull(::language).distinct().ifEmpty { null }?.let { context.getString(R.string.crisis_languages, list(it)) }

    /** What the line's button says. [CrisisLine.isDialedByHand] lines have none. */
    fun action(line: CrisisLine): String {
        val number = leftToRight(line.display.orEmpty())
        val keyword = line.keyword?.let(::leftToRight)
        return when (line.kind) {
            LineKind.CALL -> context.getString(R.string.crisis_call, number)
            LineKind.TEXT -> if (keyword == null) context.getString(R.string.crisis_text, number) else context.getString(R.string.crisis_textKeyword, keyword, number)
            LineKind.WHATSAPP -> if (keyword == null) context.getString(R.string.crisis_whatsapp, number) else context.getString(R.string.crisis_whatsappKeyword, keyword, number)
            // For people who are deaf it is a video call in sign language, not a chat.
            LineKind.WEB -> if (line.audience == LineAudience.DEAF) context.getString(R.string.crisis_openWebsite, leftToRight(website(line))) else context.getString(R.string.crisis_web)
        }
    }

    /** "988lifeline.org" */
    private fun website(line: CrisisLine): String = line.url.orEmpty().removePrefix("https://").removePrefix("www.").substringBefore('/')

    /** "911, 988, and Crisis Text Line": what "Get help now" leads to. Null when the country has none of them. */
    fun summary(crisis: CrisisResolution): String? = listOfNotNull(
        crisis.emergency.firstOrNull()?.let { leftToRight(it.display) },
        crisis.mainLine?.let { line -> line.display?.let(::leftToRight) ?: inOnePiece(line.name) },
        crisis.textLine?.name?.let(::inOnePiece),
    ).distinct().ifEmpty { null }?.let(::list)

    private fun list(words: List<String>): String = ListFormatter.getInstance(locale).format(words)

    /** Null when the phone has no name for it. */
    private fun language(code: String): String? {
        val language = Locale.forLanguageTag(code)
        return language.getDisplayLanguage(locale).takeIf { it.isNotBlank() && it != language.language }
    }

    private fun isReaders(code: String): Boolean = base(code) == base(locale.toLanguageTag())

    /** Codes in one form: "he" and "iw" are the same, and Norwegian is written "no" or "nb". */
    private fun base(tag: String): String = Locale.forLanguageTag(tag).language.let { if (it == "no") "nb" else it }
}

@Composable
fun rememberCrisisWords(): CrisisWords {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current) { CrisisWords(context) }
}
