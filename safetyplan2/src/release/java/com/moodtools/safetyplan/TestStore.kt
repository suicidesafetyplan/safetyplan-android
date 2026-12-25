package com.moodtools.safetyplan

import android.app.Activity
import android.content.Intent

/** Does nothing: separate test folders are for debug builds. */
object TestStore {
    fun use(@Suppress("UNUSED_PARAMETER") activity: Activity, @Suppress("UNUSED_PARAMETER") intent: Intent): Boolean = false
}
