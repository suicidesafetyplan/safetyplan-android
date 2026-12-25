package com.moodtools.safetyplan

import android.app.Activity
import android.content.Intent
import com.moodtools.safetyplan.core.legacy.LegacyData
import com.moodtools.safetyplan.core.legacy.LegacySource
import java.io.File

/**
 * Debug builds only: `am start -S … --es sp_store <name>` keeps everything in a folder of its own, so a test
 * starts clean and nobody's data is touched. 1.x's data isn't read then.
 */
object TestStore {
    private var inUse: String? = null

    /** True when the folder changed. */
    fun use(activity: Activity, intent: Intent): Boolean {
        val name = intent.getStringExtra("sp_store")?.filter { it.isLetterOrDigit() || it in "-_" }?.takeIf { it.isNotEmpty() } ?: return false
        if (name == inUse) return false
        inUse = name
        val app = activity.application as SafetyPlanApp
        app.use(AppGraph(app, NothingOld, File(app.filesDir, "stores/$name"), File(app.noBackupFilesDir, "stores/$name")))
        return true
    }

    private val NothingOld = LegacySource { LegacyData(emptyMap(), emptyMap(), emptyMap(), wasUsed = false, isDamaged = false) }
}
