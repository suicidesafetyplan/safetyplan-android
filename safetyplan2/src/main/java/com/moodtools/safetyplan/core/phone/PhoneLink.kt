package com.moodtools.safetyplan.core.phone

/**
 * A number a person typed, as digits to dial. Spaces, dashes and brackets never stop a call, digits of other
 * scripts become 0–9, and the number ends at an extension, so "555-1234 x204" dials 5551234 and never a wrong
 * number. A number spelled with letters ("1-800-273-TALK") is dialed in full. The same rules as on iPhone, tested against the shared list (fixtures/phone-numbers.json).
 */
object PhoneLink {
    /** The digits to dial, with a leading + if there is one. Null when there is nothing safe to dial: show and copy the text instead. */
    fun dialable(phone: String?): String? = parse(phone)?.dial

    /** The same number however it is written: the same digits to dial, and the same extension after them. */
    fun isSame(a: String, b: String): Boolean {
        val one = parse(a) ?: return false
        return one == parse(b)
    }

    /** @property rest what follows the number and isn't dialed ("x204"). */
    private data class Parsed(val dial: String, val rest: String)

    private fun parse(phone: String?): Parsed? {
        if (phone == null) return null
        val plain = asciiDigits(phone)

        // "*67 555 0100", "#31#5550100": a dialing code. Without its star it would be a different number.
        val first = plain.indexOfFirst { it.isAsciiDigit() || it == '+' || it == '*' || it == '#' }
        if (first < 0) return null
        if (plain[first] in "*#" && plain.getOrNull(first + 1)?.isAsciiDigit() == true) return null

        // "+44 (0)20 …" and "0044 (0)20 …": the 0 in brackets is only dialed without the country code.
        val digitsAndPlus = plain.filter { it.isAsciiDigit() || it == '+' }
        val isInternational = digitsAndPlus.startsWith("+") || digitsAndPlus.startsWith("00")
        val text = if (isInternational) plain.replace("(0)", "") else plain

        spelledNumber(text)?.let { return it }

        val dial = StringBuilder()
        var hasDigit = false
        var rest = ""
        for ((index, character) in text.withIndex()) {
            when {
                character.isAsciiDigit() -> {
                    dial.append(character)
                    hasDigit = true
                }
                character == '+' && dial.isEmpty() -> dial.append(character)
                hasDigit && (character.isLetter() || character in "#*,;") -> {
                    rest = text.substring(index).trim()
                    break
                }
            }
        }
        // Words with a stray digit ("flat 4") are a note, not a number; "15" and "911" alone are numbers.
        val fewest = if (plain.any(Char::isLetter)) 3 else 1
        if (dial.count { it.isAsciiDigit() } < fewest || isTooLong(dial.toString())) return null
        return Parsed(dial.toString(), rest)
    }

    /**
     * A number partly written in letters, as on a phone's keypad. Only where the letters must be part of the number:
     * after a free-call prefix with most of the number still missing, or as the last four of a US-style number
     * ("212-555-HELP"). Anything else after the digits is a word or an extension.
     */
    private fun spelledNumber(text: String): Parsed? {
        val start = text.indexOfFirst { it.isAsciiDigit() || it == '+' }
        if (start < 0) return null // "Cell #"
        val number = text.substring(start)
        // The number without its spaces, dashes, dots and brackets, and where each character came from.
        val compact = StringBuilder()
        val places = mutableListOf<Int>()
        for ((index, character) in number.withIndex()) {
            when {
                character.isAsciiDigit() || character in 'A'..'Z' || character in 'a'..'z' || (character == '+' && index == 0) -> {
                    compact.append(character.uppercaseChar())
                    places += index
                }
                character.isWhitespace() || character.category == CharCategory.DASH_PUNCTUATION || character in ".()/" -> Unit
                else -> break
            }
        }

        var length = 0
        FREE_CALL.find(compact)?.let { prefix ->
            val word = compact.substring(prefix.value.length).take(7)
            if (word.length >= 6 && word.count { it.isLetter() } >= 4 && word.takeWhile { it.isDigit() }.length <= 3 &&
                EXTENSION.find(word) == null
            ) {
                length = prefix.value.length + word.length
            }
        }
        if (length == 0) length = US_STYLE.find(number)?.value?.count { it.isLetterOrDigit() || it == '+' } ?: return null

        val dial = compact.take(length).map { if (it in 'A'..'Z') KEYS[it - 'A'] else it }.joinToString("")
        return Parsed(dial, number.substring(places[length - 1] + 1).trim())
    }

    /** Longer than any number in the world: two numbers in one field. Together they would call someone else. */
    private fun isTooLong(dial: String): Boolean = when {
        dial.startsWith("+") -> dial.length - 1
        dial.startsWith("00") -> dial.length - 2
        dial.startsWith("011") -> dial.length - 3
        else -> dial.length
    } > 15

    private val FREE_CALL = Regex("""^(?:(?:\+?1|001)?8(?:00|33|44|55|66|77|88)|0800|0808|0508|1300)""")
    private val EXTENSION = Regex("^[0-9]*(?:X|EXT)[0-9]")
    private val US_STYLE = Regex("""^(?:\+?1[-. ]?)?\(?[2-9][0-9]{2}\)?[-. ]?[0-9]{3}[-.][A-Z]{4}(?![A-Za-z0-9])""")
    private const val KEYS = "22233344455566677778889999"

    /** Every script's digits as 0–9, the wide + * # as the plain ones, and invisible marks (as pasted from contacts) removed. */
    private fun asciiDigits(text: String): String = buildString(text.length) {
        var index = 0
        while (index < text.length) {
            val point = text.codePointAt(index)
            index += Character.charCount(point)
            val digit = if (Character.isDigit(point)) Character.digit(point, 10) else -1
            when {
                digit >= 0 -> append('0' + digit)
                point == 0xFF0B || point == 0xFE62 -> append('+')
                point == 0xFF0A || point == 0xFE61 -> append('*')
                point == 0xFF03 || point == 0xFE5F -> append('#')
                Character.getType(point) == Character.FORMAT.toInt() -> Unit
                else -> appendCodePoint(point)
            }
        }
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'
}
