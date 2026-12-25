package com.moodtools.safetyplan

import android.content.Context
import android.content.Intent

/** Where the shortcuts on the app's icon lead. They only open the app: nothing is ever dialed. */
enum class Place(val action: String) {
    PLAN("com.moodtools.safetyplan.OPEN_PLAN"),
    CRISIS("com.moodtools.safetyplan.OPEN_CRISIS");

    fun intent(context: Context): Intent =
        Intent(action).setClass(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    companion object {
        /** Null for any other start, and when the app is opened again from the recent apps, which repeats the intent. */
        fun of(intent: Intent): Place? =
            entries.firstOrNull { it.action == intent.action }?.takeIf { intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }
    }
}
