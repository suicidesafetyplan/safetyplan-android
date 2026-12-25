package com.moodtools.safetyplan

import android.content.Context
import com.moodtools.safetyplan.core.crisis.AndroidCountrySources
import com.moodtools.safetyplan.core.crisis.CountrySources
import com.moodtools.safetyplan.core.crisis.CrisisRepository
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.legacy.LegacyImporter
import com.moodtools.safetyplan.core.legacy.LegacyLabels
import com.moodtools.safetyplan.core.legacy.LegacySource
import com.moodtools.safetyplan.core.legacy.PreferencesLegacySource
import com.moodtools.safetyplan.core.plan.DraftStore
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanStore
import com.moodtools.safetyplan.core.settings.SettingsStore
import com.moodtools.safetyplan.core.settings.SetupStatus
import com.moodtools.safetyplan.ui.setup.SetupDrafts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import java.io.File

/** What the first screen needs to know. */
data class Launch(
    val import: LegacyImport,
    /** A new person: no plan, 1.x never used here, and they haven't answered the first screen yet. */
    val showsSetup: Boolean,
)

/**
 * Everything the screens share, made once per process by [SafetyPlanApp].
 *
 * Files: `files/plan/` (the plan, its backup, replaced and damaged copies), `files/drafts.json`,
 * `files/settings.json`, `files/import.json`, and `no_backup/crisis/` (the last hotline download).
 */
class AppGraph(
    context: Context,
    private val legacySource: LegacySource = PreferencesLegacySource(context),
    files: File = context.applicationContext.filesDir,
    noBackupFiles: File = context.applicationContext.noBackupFilesDir,
) {
    private val app = context.applicationContext

    /** For work that must finish even if its screen closes. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val plan = PlanStore(File(files, "plan"))
    val drafts = DraftStore(files)
    val settings = SettingsStore(files)
    val countrySources: CountrySources = AndroidCountrySources(app)
    val crisis = CrisisRepository(
        builtIn = { app.assets.open(CRISIS_ASSET).use { it.readBytes() } },
        folder = File(noBackupFiles, "crisis"),
    )
    private val importer = LegacyImporter(
        legacySource, plan, files,
        labels = { LegacyLabels(app.getString(R.string.contact_therapist), app.getString(R.string.contact_psychiatrist)) },
    )

    private val launch: Deferred<Launch> = scope.async(Dispatchers.IO, CoroutineStart.LAZY) {
        val import = try {
            importer.run()
        } catch (_: Exception) {
            // Never a reason not to open: the crisis lines must be there. It is tried again at the next launch.
            LegacyImport.Incomplete(Plan(), isSaved = false)
        }
        plan.load()
        SetupDrafts.addToPlan(plan, drafts)
        val state = plan.state.value
        val isNew = import == LegacyImport.NothingToDo && state.plan.isEmpty && state.problem == null &&
            settings.settings.value.setup == SetupStatus.NOT_STARTED && !legacySource.read().wasUsed
        Launch(import, isNew)
    }

    /** Reads the plan and imports 1.x's data, once however many times the app is opened. Wait for it before showing the plan. */
    suspend fun launch(): Launch = launch.await()

    companion object {
        const val CRISIS_ASSET = "crisis/lines.json"
    }
}
