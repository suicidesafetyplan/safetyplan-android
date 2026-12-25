package com.moodtools.safetyplan.core.settings

import com.moodtools.safetyplan.core.storage.FileSystem
import com.moodtools.safetyplan.core.storage.JsonStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import java.io.File

/** Where someone is with "Set up my plan". */
@Serializable
enum class SetupStatus {
    /** Never answered the first screen. */
    NOT_STARTED,

    /** Chose "Skip for now": Plan offers "Set up my plan". */
    SKIPPED,

    /** Left partway: Plan offers "Finish setting up", from [Settings.setupStep]. */
    IN_PROGRESS,

    /** Finished, or closed the row on Plan for good. */
    DONE,
}

/** The app's own settings. Never exported with the plan. */
@Serializable
data class Settings(
    /** The country chosen for hotlines: a hotline entry's id ("GB", "BE-nl") or a country code. Null: from the phone. */
    val country: String? = null,
    /** Countries "Are you in Spain?" has already asked about. */
    val askedCountries: Set<String> = emptySet(),
    val setup: SetupStatus = SetupStatus.NOT_STARTED,
    /** The setup step left off at, from 0. */
    val setupStep: Int = 0,
)

/** Settings, in `files/settings.json`. */
class SettingsStore(folder: File, files: FileSystem = FileSystem.real, io: CoroutineDispatcher = Dispatchers.IO) {
    private val store = JsonStore(File(folder, "settings.json"), Settings.serializer(), Settings(), files, io)

    val settings: StateFlow<Settings> get() = store.value

    suspend fun update(change: (Settings) -> Settings): Boolean = store.update(change)

    /** The person's own choice of country; null goes back to the phone's. */
    suspend fun chooseCountry(id: String?): Boolean = update { it.copy(country = id) }
}
