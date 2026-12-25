package com.moodtools.safetyplan.core.crisis

import android.icu.util.TimeZone
import com.moodtools.safetyplan.core.settings.Settings

/**
 * "Are you in Spain?": when the phone's time zone is in a different country from the numbers being shown.
 * Asked once per country, and nothing changes without a yes. Store the answer either way with [answered].
 */
object CountrySuggestion {
    /**
     * The country to ask about, or null.
     * @param zoneRegion the time zone's country ([phoneZoneRegion]).
     * @param current the country in use ([CrisisResolution.region]).
     * @param asked `Settings.askedCountries`.
     */
    fun suggest(data: CrisisData, zoneRegion: String?, current: String?, asked: Set<String>): String? {
        val region = CrisisResolver.country(zoneRegion) ?: return null
        if (region == current || region in asked || data.entries(region).isEmpty()) return null
        if (region == "RS" && current == "XK") return null // Kosovo's phones use Belgrade's time zone.
        return region
    }

    /**
     * The settings after the answer. Yes to the country the phone names by itself goes back to automatic.
     * @param automaticRegion [CrisisResolver.automaticRegion].
     */
    fun answered(settings: Settings, region: String, accepted: Boolean, automaticRegion: String?): Settings = settings.copy(
        askedCountries = settings.askedCountries + region,
        country = if (accepted) region.takeIf { it != automaticRegion } else settings.country,
    )

    /** "Europe/Madrid" is in "ES". Null for zones that are in no one country. */
    fun regionOf(zoneId: String): String? = try {
        CrisisResolver.country(TimeZone.getRegion(zoneId))
    } catch (_: IllegalArgumentException) {
        null
    }

    /** The country of the phone's time zone now. */
    fun phoneZoneRegion(): String? = regionOf(java.util.TimeZone.getDefault().id)
}
