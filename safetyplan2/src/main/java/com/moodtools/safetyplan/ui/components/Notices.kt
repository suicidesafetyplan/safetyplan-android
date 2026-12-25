package com.moodtools.safetyplan.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Short messages at the bottom of whichever screen is open, read aloud by TalkBack: "Saved". */
class Notices(private val scope: CoroutineScope) {
    val host = SnackbarHostState()

    fun show(text: String) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            host.showSnackbar(text, duration = SnackbarDuration.Short)
        }
    }
}

/** Provided by `AppShell`. */
val LocalNotices = staticCompositionLocalOf<Notices> { error("No Notices") }

@Composable
fun rememberNotices(): Notices {
    val scope = rememberCoroutineScope()
    return remember { Notices(scope) }
}

/** Copies a number or an address and says so (Android 13 and later say it themselves). */
@Composable
fun rememberCopier(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val copied = stringResource(R.string.common_copied)
    return { text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(text, text)))
            if (Build.VERSION.SDK_INT < 33) notices.show(copied)
        }
    }
}

/** Opens another app, or says that none can. */
@Composable
fun rememberOpener(): (Intent) -> Unit {
    val context = LocalContext.current
    val notices = LocalNotices.current
    val problem = stringResource(R.string.problem_cantOpen)
    return { intent -> if (!context.open(intent)) notices.show(problem) }
}

/** False when no app on the device can open it. */
fun Context.open(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

/** A question or a message. [confirm] is the filled button; without [dismiss] there is only that one. */
@Composable
fun Dialog(title: String, text: String?, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, dismiss: String? = null) {
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.focusMark { onDismiss(); true },
        confirmButton = { FilledButton(confirm, onConfirm, Modifier, isSmall = true) },
        dismissButton = dismiss?.let { { WordButton(it, onDismiss, isLink = true) } },
        title = { Text(title) },
        text = text?.let { { Text(it, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyLarge) } },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    )
}

/** A question with more than two answers, one under the other. The first is the filled one. */
@Composable
fun ChoiceDialog(title: String, text: String?, choices: List<Pair<String, () -> Unit>>, cancel: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, modifier = Modifier.focusMark { onDismiss(); true },
        confirmButton = { WordButton(cancel, onDismiss, isLink = true) },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                if (text != null) Text(text, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
                choices.forEachIndexed { index, (label, choose) -> if (index == 0) FilledButton(label, choose) else TonalButton(label, choose) }
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    )
}
