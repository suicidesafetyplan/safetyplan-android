package com.moodtools.safetyplan

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.moodtools.safetyplan.ui.AppShell
import com.moodtools.safetyplan.ui.theme.SafetyPlanTheme
import kotlinx.coroutines.launch

/** The one activity. Launchers start it through the manifest's alias with 1.x's name. */
class MainActivity : ComponentActivity() {
    private var launched by mutableStateOf<Launch?>(null)

    /** A plan opened from another app, until it has been read. */
    private var file by mutableStateOf<Uri?>(null)

    /** Where a shortcut asked to go, until it is open. */
    private var place by mutableStateOf<Place?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        TestStore.use(this, intent)
        lifecycleScope.launch { launched = graph.launch() }
        if (savedInstanceState == null) {
            file = planFile(intent)
            place = Place.of(intent)
        }
        setContent {
            SafetyPlanTheme { AppShell(launched, file, { file = null }, place, { place = null }) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        planFile(intent)?.let { file = it }
        Place.of(intent)?.let { place = it }
        if (TestStore.use(this, intent)) {
            finish()
            startActivity(intent)
        }
    }

    /** Not when the app is opened again from the recent apps: that repeats the intent that started it. */
    private fun planFile(intent: Intent): Uri? =
        intent.data?.takeIf { intent.action == Intent.ACTION_VIEW && it.scheme == "content" && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }

    override fun onStart() {
        super.onStart()
        graph.scope.launch { graph.crisis.checkForUpdate() }
    }
}
