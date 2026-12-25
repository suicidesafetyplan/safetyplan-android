package com.moodtools.safetyplan

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

/** The shortcuts on the app icon: discreet names, and they only ever open the app. */
@RunWith(RobolectricTestRunner::class)
class ShortcutsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `opening the app again from the recent apps doesn't repeat it`() {
        assertNull(Place.of(Intent(Place.CRISIS.action).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        assertNull(Place.of(Intent(Intent.ACTION_MAIN)))
    }

    @Test fun `the shortcuts open Plan and Crisis`() {
        val launcher = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), PackageManager.GET_META_DATA).single()
        assertEquals(R.xml.shortcuts, launcher.activityInfo.metaData.getInt("android.app.shortcuts"))
        val android = "http://schemas.android.com/apk/res/android"
        assertEquals(listOf("Plan", "Call or text"), listOf(R.string.shortcut_plan, R.string.shortcut_crisis).map(context::getString))
        val found = buildList {
            context.resources.getXml(R.xml.shortcuts).use { xml ->
                while (xml.next() != XmlPullParser.END_DOCUMENT) {
                    if (xml.eventType == XmlPullParser.START_TAG && xml.name == "intent") {
                        assertEquals(context.packageName, xml.getAttributeValue(android, "targetPackage"))
                        assertEquals(MainActivity::class.java.name, xml.getAttributeValue(android, "targetClass"))
                        add(xml.getAttributeValue(android, "action"))
                    }
                }
            }
        }
        assertEquals(Place.entries.map { it.action }, found)
    }
}
