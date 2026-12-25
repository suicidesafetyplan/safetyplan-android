package com.moodtools.safetyplan.core.legacy

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.IOException

/** What the old app (1.x) left on this phone, as it saved it. */
data class LegacyData(
    /** The `SafetyPlan` file: every list, the contacts and the extra note. */
    val safetyPlan: Map<String, String> = emptyMap(),
    /** The `FriendsFamily` file: the oldest contacts, by name. */
    val friendsFamily: Map<String, String> = emptyMap(),
    /** The `PhoneNumbers` file: the oldest counselor's and psychiatrist's numbers. */
    val phoneNumbers: Map<String, String> = emptyMap(),
    /** The old app has been opened on this phone, even if nothing was written in it. */
    val wasUsed: Boolean = false,
    /** A file could not be read as saved. What is here is what could still be made out. */
    val isDamaged: Boolean = false,
)

/** Reads the old app's data. Never changes it. */
fun interface LegacySource {
    fun read(): LegacyData
}

/**
 * The old app's SharedPreferences. Read only: nothing in the app may ever edit, clear or delete these files,
 * so a plan can always be read again. (Opening a SharedPreferences file and reading it writes nothing.)
 */
class PreferencesLegacySource(context: Context) : LegacySource {
    private val app = context.applicationContext

    override fun read(): LegacyData {
        val safetyPlan = read("SafetyPlan")
        val friendsFamily = read("FriendsFamily")
        val phoneNumbers = read("PhoneNumbers")
        val defaults = read("${app.packageName}_preferences")
        val all = listOf(safetyPlan, friendsFamily, phoneNumbers, defaults)
        return LegacyData(
            safetyPlan.values, friendsFamily.values, phoneNumbers.values,
            wasUsed = all.any { it.values.isNotEmpty() || it.isDamaged },
            isDamaged = safetyPlan.isDamaged || friendsFamily.isDamaged || phoneNumbers.isDamaged,
        )
    }

    private class Contents(val values: Map<String, String>, val isDamaged: Boolean)

    private fun read(name: String): Contents {
        // Android reads a damaged file as an empty one and says nothing, so look at the file itself as well,
        // and before: opening it can already swap in Android's own backup of it.
        val file = File(File(app.applicationInfo.dataDir, "shared_prefs"), "$name.xml")
        val text = listOf(File(file.path + ".bak"), file).firstNotNullOfOrNull { candidate ->
            try {
                if (candidate.exists()) candidate.readText() else null
            } catch (_: IOException) {
                ""
            }
        } ?: return Contents(emptyMap(), isDamaged = false)
        val values = values(app.getSharedPreferences(name, Context.MODE_PRIVATE))
        if (values.isNotEmpty() || isCompleteAndEmpty(text)) return Contents(values, isDamaged = false)
        return Contents(LegacySalvage.strings(text), isDamaged = true)
    }

    private fun values(preferences: SharedPreferences): Map<String, String> =
        preferences.all.mapNotNull { (key, value) -> if (value == null) null else key to value.toString() }.toMap()

    /** A preferences file nothing was ever saved in: `<map />` or `<map></map>`. */
    private fun isCompleteAndEmpty(text: String): Boolean = EMPTY_MAP.containsMatchIn(text)

    private companion object {
        val EMPTY_MAP = Regex("<map\\s*/>\\s*$|<map>\\s*</map>\\s*$")
    }
}

/** Picks the saved words out of a preferences file that is cut off or broken. */
internal object LegacySalvage {
    fun strings(text: String): Map<String, String> = ENTRY.findAll(text).associate { match ->
        unescape(match.groupValues[1]) to unescape(match.groupValues[2])
    }

    /** Each `<string name="KEY">words</string>`; the last one may end where the file does. */
    private val ENTRY = Regex("<string name=\"([^\"]*)\">([^<]*)")

    private val ESCAPE = Regex("&(#x?[0-9a-fA-F]+|[a-z]+);")

    private fun unescape(text: String): String = ESCAPE.replace(text) { match ->
        when (val name = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val point = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
                if (name.startsWith("#") && point != null && Character.isValidCodePoint(point)) String(Character.toChars(point)) else match.value
            }
        }
    }
}
