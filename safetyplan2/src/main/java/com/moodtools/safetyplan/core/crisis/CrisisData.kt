package com.moodtools.safetyplan.core.crisis

import java.net.URLEncoder

/** Which service an emergency number reaches. */
enum class EmergencyService(val id: String) { ALL("all"), POLICE("police"), AMBULANCE("ambulance"), FIRE("fire") }

/** An emergency number. [display] is what people read, [dial] what the phone gets. */
data class EmergencyNumber(
    val display: String,
    val dial: String,
    /** Null when a later file names a service this version doesn't know: show no label. */
    val service: EmergencyService?,
)

/** What kind of help a line gives, for its label. */
enum class LineType(val id: String) { SUICIDE("suicide"), MENTAL_HEALTH("mental-health"), GENERAL("general") }

/** How a line is reached. */
enum class LineKind(val id: String) { CALL("call"), TEXT("text"), WHATSAPP("whatsapp"), WEB("web") }

/** Who a line is for, when it isn't for everyone. Always shown with the line. */
enum class LineAudience(val id: String) { YOUTH("youth"), VETERANS("veterans"), DEAF("deaf"), LGBTQ("lgbtq") }

/** One helpline. Names, numbers and keywords are shown as they are in every language. */
data class CrisisLine(
    val name: String,
    /** Null when a later file names a type this version doesn't know: show no label. */
    val type: LineType?,
    val kind: LineKind,
    /** Null only for [LineKind.WEB]. */
    val display: String?,
    /** Digits with an optional + first. Null for [LineKind.WEB] and when the line [isDialedByHand]. */
    val dial: String?,
    /** The word to send, for a text or WhatsApp line that asks for one. */
    val keyword: String?,
    val url: String?,
    /** Null when not known: say nothing about cost. */
    val isFree: Boolean?,
    /** Null when not known. */
    val isOpen24h: Boolean?,
    /** Short text with digits, "09:00–24:00", shown as written. */
    val hours: String?,
    /** Language codes it answers in ("en"). */
    val languages: List<String>,
    /** False for a line only for some people. Such a line is never the main one. */
    val isForEveryone: Boolean,
    /** Who it is for when not [isForEveryone]; null then means a group this version doesn't know. */
    val audience: LineAudience?,
) {
    /** A number with * or # ("*4141"), which phones may not dial from an app: show it with Copy and no Call button. */
    val isDialedByHand: Boolean get() = kind == LineKind.CALL && dial == null

    /** Another way to reach the same service, with the same small print: one that has other hours needs its own. */
    internal fun isSameServiceAs(other: CrisisLine): Boolean =
        name == other.name && isForEveryone && other.isForEveryone && !isDialedByHand && type == other.type && isFree == other.isFree &&
            isOpen24h == other.isOpen24h && hours == other.hours && languages == other.languages

    /** `https://wa.me/…` for a WhatsApp line, the page for a web chat, else null. */
    val link: String?
        get() = when (kind) {
            LineKind.WEB -> url
            LineKind.WHATSAPP -> dial?.let { number ->
                val words = keyword?.let { "?text=" + URLEncoder.encode(it, "UTF-8").replace("+", "%20") }.orEmpty()
                "https://wa.me/" + number.removePrefix("+") + words
            }
            LineKind.CALL, LineKind.TEXT -> null
        }
}

/** A country's numbers, or those for one language of a country that has separate lines (Belgium: "BE-nl", "BE-fr"). */
data class CrisisEntry(
    /** "GB", "BE-nl". What `Settings.country` stores. */
    val id: String,
    /** The country's ISO code. */
    val region: String,
    /** Set only when the country has one entry per language. */
    val language: String?,
    /** Main one first. Empty for the few places with no emergency number (Tokelau): say nothing, never another country's. */
    val emergency: List<EmergencyNumber>,
    val lines: List<CrisisLine>,
) {
    /**
     * The helpline for everyone. Null when the country has none, even if it has one for some people or one
     * that can only be dialed by hand: those are in [otherLines].
     */
    val mainLine: CrisisLine? get() = lines.firstOrNull { it.isForEveryone && !it.isDialedByHand }

    /** The text line for everyone, when it isn't the [mainLine] itself. */
    val textLine: CrisisLine? get() = lines.firstOrNull { it.isForEveryone && it.kind == LineKind.TEXT && it !== mainLine }

    /** Every line that isn't [mainLine] or [textLine]. Show each one's [CrisisLine.audience] when it has one. */
    val otherLines: List<CrisisLine> get() = lines.filter { it !== mainLine && it !== textLine }

    /** The same lines as Crisis shows them. */
    val cards: CrisisCards
        get() {
            val rest = (listOfNotNull(textLine) + otherLines).toMutableList()
            fun card(first: CrisisLine?): List<CrisisLine> {
                if (first == null) return emptyList()
                rest.removeAll { it === first }
                val ways = rest.filter { it.isSameServiceAs(first) }
                rest.removeAll(ways)
                return listOf(first) + ways
            }
            val main = card(mainLine)
            val text = card(rest.firstOrNull { it.isForEveryone && it.kind == LineKind.TEXT })
            return CrisisCards(main, text, rest)
        }
}

/** What each card on Crisis holds. "Call 988" and "Text 988" reach the same service, so they are on one card. */
data class CrisisCards(
    /** The main line, then the other ways to reach it. */
    val main: List<CrisisLine> = emptyList(),
    /** The first text line of another service, then the other ways to reach that one. */
    val text: List<CrisisLine> = emptyList(),
    /** More helplines. */
    val more: List<CrisisLine> = emptyList(),
)

/** Every country's numbers, from one checked `lines.json`. */
data class CrisisData(
    val revision: Int,
    /** "2026-12-24". */
    val updated: String,
    val entries: List<CrisisEntry>,
) {
    fun entry(id: String): CrisisEntry? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }

    fun entries(region: String): List<CrisisEntry> = entries.filter { it.region.equals(region, ignoreCase = true) }
}
