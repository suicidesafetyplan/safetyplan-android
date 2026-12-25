package com.moodtools.safetyplan.ui.crisis

import com.moodtools.safetyplan.core.crisis.CountrySources
import com.moodtools.safetyplan.core.crisis.CrisisData
import com.moodtools.safetyplan.core.crisis.CrisisEntry
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.ui.components.countryName
import java.text.Collator
import java.text.Normalizer
import java.util.Locale

/** One row of the country list: a country, or one language of a country with a line for each (Belgium). */
data class CountryOption(val id: String, val name: String, private val otherNames: List<String> = emptyList()) {
    private val searched = CountrySearch.fold(name)
    private val searchedOthers = otherNames.map(CountrySearch::fold)

    /** 0 is the best: a whole short name, then names beginning with the words, a word in it, or anywhere. Null: not found. */
    internal fun rank(words: String): Int? = when {
        searched == words || words in searchedOthers -> 0
        searched.startsWith(words) -> 1
        " $words" in searched || searchedOthers.any { it.startsWith(words) } -> 2
        words in searched -> 3
        else -> null
    }
}

object CountrySearch {
    /** Every country in the file, by its name in the reader's language and order, with [current] first. */
    fun options(data: CrisisData, words: CrisisWords, current: String?): List<CountryOption> {
        val order = Collator.getInstance(words.locale)
        return data.entries.map { CountryOption(it.id, words.country(it), otherNames(it)) }
            .sortedWith { a, b -> order.compare(a.name, b.name) }.sortedBy { it.id != current }
    }

    /** The countries the search finds, best first. Capitals, accents and punctuation don't matter. */
    fun find(options: List<CountryOption>, query: String): List<CountryOption> {
        val words = fold(query)
        if (words.isEmpty()) return options
        return options.mapNotNull { option -> option.rank(words)?.let { it to option } }.sortedBy { it.first }.map { it.second }
    }

    /** What to store for a choice. The country the phone names by itself is null: it goes on following the phone. */
    fun stored(id: String, data: CrisisData, sources: CountrySources): String? =
        id.takeIf { it != CrisisResolver.resolve(data, null, sources).entry?.id }

    /** "Côte d’Ivoire" as "cote divoire", "U.S.A." as "usa", "İtalya" as "italya". */
    internal fun fold(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(MARKS, "")
        .lowercase(Locale.ROOT)
        .map { PLAIN[it] ?: it.toString() }.joinToString("")
        .replace(MARKS, "")
        .filterNot { it in ".'’ʼ`" }
        .map { if (it.isLetterOrDigit() || it.category in VOWEL_SIGNS) it else ' ' }.joinToString("")
        .trim().replace(Regex(" +"), " ")

    /** Accents, and the vowel points of Hebrew and Arabic. The vowel signs of Hindi, Thai and others are letters, not accents. */
    private val MARKS = Regex("[\\u0300-\\u036F\\u0591-\\u05C7\\u064B-\\u065F\\u0670]")
    private val VOWEL_SIGNS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)

    /** Letters that aren't a plain one with an accent. */
    private val PLAIN = mapOf('ı' to "i", 'ł' to "l", 'ø' to "o", 'đ' to "d", 'ð' to "d", 'þ' to "th", 'æ' to "ae", 'œ' to "oe", 'ß' to "ss", 'ё' to "е")

    /** The country's English name, and short names people type that the full name doesn't have ("UK" must not find only Ukraine). */
    private fun otherNames(entry: CrisisEntry): List<String> = listOf(countryName(entry.region, Locale.ENGLISH)) + SHORT_NAMES[entry.region].orEmpty()

    private val SHORT_NAMES = mapOf(
        "GB" to listOf("UK", "Great Britain", "England", "Scotland", "Wales", "Northern Ireland"),
        "US" to listOf("USA", "US", "America"),
        "AE" to listOf("UAE"),
        "NL" to listOf("Holland"),
        "CZ" to listOf("Czech Republic"),
        "TR" to listOf("Turkey"),
        "CI" to listOf("Ivory Coast"),
        "CD" to listOf("DRC"),
        "MM" to listOf("Burma"),
        "SZ" to listOf("Swaziland"),
        "MK" to listOf("Macedonia"),
        "CV" to listOf("Cabo Verde"),
        "TL" to listOf("East Timor"),
    )
}
