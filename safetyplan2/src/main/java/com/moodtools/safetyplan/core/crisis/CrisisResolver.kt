package com.moodtools.safetyplan.core.crisis

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.telephony.TelephonyManager
import java.util.Locale

/** What the phone says about where it is. Injected so the order can be tested. */
interface CountrySources {
    /** The countries the phone names, best first: SIM, network, region. Blank or null when it doesn't know. */
    fun regions(): List<String?>

    /** The person's languages, best first ("nl"). Only picks between one country's own entries (Belgium). */
    fun languages(): List<String>
}

/** The phone's own answers. Needs no permission. */
class AndroidCountrySources(context: Context) : CountrySources {
    private val app = context.applicationContext

    override fun regions(): List<String?> {
        val telephony = app.getSystemService(TelephonyManager::class.java)
        return listOf(
            runCatching { telephony?.simCountryIso }.getOrNull(),
            runCatching { telephony?.networkCountryIso }.getOrNull(),
        ) + systemLocales().map(::region)
    }

    override fun languages(): List<String> = systemLocales().map { it.language }.distinct()

    /**
     * Not `Locale.getDefault()`: once someone picks a language for the app (Android 13 and later), that is the
     * app's, and choosing "Português (Brasil)" doesn't mean being in Brazil.
     */
    private fun systemLocales(): List<Locale> {
        val list = (if (Build.VERSION.SDK_INT >= 33) app.getSystemService(LocaleManager::class.java)?.systemLocales else null)
            ?: Resources.getSystem().configuration.locales
        return List(list.size()) { list[it] }
    }

    companion object {
        /** The region chosen apart from the language ("en-US-u-rg-gbzzzz"), else the language's own. */
        internal fun region(locale: Locale): String? =
            locale.getUnicodeLocaleType("rg")?.takeIf { it.length >= 2 }?.take(2) ?: locale.country
    }
}

/** The numbers to show, and for which country. */
data class CrisisResolution(
    /** The country in use, or null when nothing says: ask the person to choose one. */
    val region: String?,
    /** Its numbers. Null when [region] is null, or not in the file. */
    val entry: CrisisEntry?,
    /** The same country's entries in its other languages (Belgium). */
    val otherLanguages: List<CrisisEntry> = emptyList(),
    /** The person chose this country; otherwise it came from the phone. */
    val isChosen: Boolean = false,
) {
    /** The first is the main button. Empty when the place has none, or the country isn't known. */
    val emergency: List<EmergencyNumber> get() = entry?.emergency.orEmpty()
    val mainLine: CrisisLine? get() = entry?.mainLine
    val textLine: CrisisLine? get() = entry?.textLine
    val otherLines: List<CrisisLine> get() = entry?.otherLines.orEmpty()

    /** All of them, grouped for the screen. */
    val cards: CrisisCards get() = entry?.cards ?: CrisisCards()

    /** No helpline for everyone: show the link to [FIND_A_HELPLINE], and never another country's number. */
    val showsFindAHelpline: Boolean get() = mainLine == null

    companion object {
        const val FIND_A_HELPLINE = "https://findahelpline.com"
    }
}

/**
 * Which country's numbers someone sees: their own choice, then the SIM's country, the network's, and the
 * phone's region. The first that names a real country decides, even when that country has no line.
 */
object CrisisResolver {
    /** @param choice `Settings.country`. */
    fun resolve(data: CrisisData, choice: String?, sources: CountrySources): CrisisResolution {
        val chosen = choice?.trim()?.takeIf { it.isNotEmpty() }
        if (chosen != null) {
            data.entry(chosen)?.let { return resolution(data, it, isChosen = true) }
            country(chosen.substringBefore('-'))?.let { return resolve(data, it, sources.languages(), isChosen = true) }
        }
        val region = automaticRegion(sources) ?: return CrisisResolution(null, null)
        return resolve(data, region, sources.languages(), isChosen = false)
    }

    /** The country the phone says, without the person's choice. */
    fun automaticRegion(sources: CountrySources): String? = sources.regions().firstNotNullOfOrNull(::country)

    private fun resolve(data: CrisisData, region: String, languages: List<String>, isChosen: Boolean): CrisisResolution {
        val entries = data.entries(region)
        if (entries.isEmpty()) return CrisisResolution(region, null, isChosen = isChosen)
        val entry = languages.firstNotNullOfOrNull { language -> entries.firstOrNull { base(it.language) == base(language) } }
            ?: entries.firstOrNull { it.language == "fr" } // Belgium's French line, for someone who reads neither.
            ?: entries.first()
        return resolution(data, entry, isChosen)
    }

    private fun resolution(data: CrisisData, entry: CrisisEntry, isChosen: Boolean) =
        CrisisResolution(entry.region, entry, data.entries(entry.region) - entry, isChosen)

    private fun base(language: String?): String? = language?.substringBefore('-')?.lowercase(Locale.ROOT)

    /** A real country's code in capitals, else null ("", "001", "ZZ"), so the next source is asked. */
    internal fun country(code: String?): String? =
        code?.trim()?.uppercase(Locale.ROOT)?.takeIf { it in countries }

    /** Every ISO country, and XK, which phones use for Kosovo. */
    private val countries: Set<String> by lazy { Locale.getISOCountries().toSet() + "XK" }
}
