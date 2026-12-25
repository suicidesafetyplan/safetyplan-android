package com.moodtools.safetyplan

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.settings.SetupStatus
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The app put together: what it is called, what it asks for, and what a launch does. */
@RunWith(RobolectricTestRunner::class)
class AppTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun oldPlan() {
        // The test writes as the old app did. The new app never writes these files.
        context.getSharedPreferences("SafetyPlan", Context.MODE_PRIVATE).edit().putString("REASONTOLIVE", "My dog").putString("NAME2", "Sam").commit()
    }

    @Test fun `it updates 1_x, and old home screen icons still open it`() {
        assertEquals("com.moodtools.crisis.app", context.packageName)
        val old = ComponentName("com.moodtools.crisis.app", "com.moodtools.crisis.app.MainActivity")
        val info = context.packageManager.getActivityInfo(old, 0)
        assertEquals(MainActivity::class.java.name, info.targetActivity)
        assertTrue(info.exported)
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
        assertEquals(listOf(old.className), context.packageManager.queryIntentActivities(launcher, 0).map { it.activityInfo.name })
    }

    @Test fun `the internet is the only permission`() {
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertEquals(listOf("android.permission.INTERNET"), asked.filterNot { it.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") })
    }

    @Test fun `someone updating gets their plan and no setup, however often it opens`() = runBlocking {
        oldPlan()
        val graph = AppGraph(context)
        val launches = List(3) { async { graph.launch() } }.awaitAll()
        assertEquals(Launch(LegacyImport.Imported(2), showsSetup = false), launches.distinct().single())
        assertEquals("My dog", graph.plan.state.value.plan.items(PlanSection.REASONS_TO_LIVE).single().text)
        assertEquals(Launch(LegacyImport.NothingToDo, showsSetup = false), AppGraph(context).launch())
    }

    @Test fun `setup is for new people only, until they answer`() = runBlocking {
        val graph = AppGraph(context)
        assertTrue(graph.launch().showsSetup)
        graph.settings.update { it.copy(setup = SetupStatus.SKIPPED) }
        assertFalse(AppGraph(context).launch().showsSetup)
    }

    @Test fun `someone who only opened 1_x never sees setup`() = runBlocking {
        context.getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE).edit().putBoolean("previouslystarted", true).commit()
        assertFalse(AppGraph(context).launch().showsSetup)
    }

    @Test fun `an unreadable old plan never leads to setup`() = runBlocking {
        val folder = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
        File(folder, "SafetyPlan.xml").writeText("<map><strin")
        val launch = AppGraph(context).launch()
        assertTrue(launch.import is LegacyImport.Incomplete)
        assertFalse(launch.showsSetup)
        assertFalse(AppGraph(context).launch().showsSetup)
    }
}
