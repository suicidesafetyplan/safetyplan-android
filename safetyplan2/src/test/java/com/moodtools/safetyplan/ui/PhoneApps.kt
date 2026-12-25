package com.moodtools.safetyplan.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import org.robolectric.Shadows.shadowOf

/** Gives the test device a dialer and a messages app. Nothing is ever called: tests read the intent. */
fun Context.addPhoneApps() {
    shadowOf(packageManager).setSystemFeature("android.hardware.telephony", true)
    addApp("Dialer", Intent.ACTION_DIAL, "tel")
    addApp("Messages", Intent.ACTION_SENDTO, "smsto")
}

fun Context.addApp(name: String, action: String, scheme: String) {
    val component = ComponentName("phone", "phone.$name")
    shadowOf(packageManager).addActivityIfNotPresent(component)
    val filter = IntentFilter(action).apply { addDataScheme(scheme); addCategory(Intent.CATEGORY_DEFAULT) }
    shadowOf(packageManager).addIntentFilterForActivity(component, filter)
}
