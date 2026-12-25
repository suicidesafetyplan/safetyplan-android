package com.moodtools.safetyplan.ui.share

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.ChoiceDialog
import com.moodtools.safetyplan.ui.components.Dialog
import com.moodtools.safetyplan.ui.components.LocalNotices
import com.moodtools.safetyplan.ui.share.ImportViewModel.Outcome
import com.moodtools.safetyplan.ui.share.ImportViewModel.Step
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** The one import going on, shared by every screen. */
@Composable
fun importViewModel(): ImportViewModel {
    val graph = LocalContext.current.graph
    return viewModel(LocalActivity.current as ComponentActivity) { ImportViewModel(graph.plan, graph.drafts) { graph.launch() } }
}

/** "Import": opens the phone's file list. The questions that follow are [ImportQuestions]. */
@Composable
fun rememberImporter(): () -> Unit {
    val model = importViewModel()
    val resolver = LocalContext.current.contentResolver
    val notices = LocalNotices.current
    val cantOpen = stringResource(R.string.problem_cantOpen)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) model.open { resolver.readPlan(uri) } }
    return {
        try {
            launcher.launch(arrayOf("*/*")) // Phones don't know the file's type, so anything can be picked and is checked after.
        } catch (_: ActivityNotFoundException) {
            notices.show(cantOpen)
        }
    }
}

/** The file's bytes, up to just more than any plan can have. Null when it can't be read. */
internal suspend fun ContentResolver.readPlan(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
    try {
        openInputStream(uri)?.use { stream ->
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (bytes.size() <= PlanFile.MAX_IMPORT_BYTES) {
                val count = stream.read(buffer)
                if (count < 0) break
                bytes.write(buffer, 0, count)
            }
            bytes.toByteArray()
        }
    } catch (_: Exception) { // Whatever the other app's provider throws.
        null
    }
}

/** The questions and messages of an import, over whatever screen is open. `AppShell` shows them. */
@Composable
fun ImportQuestions(model: ImportViewModel) {
    val cancel = stringResource(R.string.common_cancel)
    when (val step = model.step) {
        null -> Unit
        is Step.Confirm -> Dialog(stringResource(R.string.import_confirmTitle), entries(step.plan), stringResource(R.string.import_button), model::import, model::close, cancel)
        is Step.Choose -> ChoiceDialog(
            stringResource(R.string.import_chooseTitle), entries(step.plan) + "\n\n" + stringResource(R.string.import_chooseText),
            listOf(stringResource(R.string.import_add) to model::add, stringResource(R.string.import_replace) to model::replace), cancel, model::close,
        )
        Step.BadFile -> BadFile(R.string.import_badFileText, model)
        Step.NewerFile -> BadFile(R.string.import_newerFileText, model)
        Step.EmptyFile -> BadFile(R.string.import_emptyFileText, model)
        Step.NotSaved -> Dialog(stringResource(R.string.problem_saveTitle), null, stringResource(R.string.common_ok), model::close, model::close)
        is Step.Done -> {
            val notices = LocalNotices.current
            val resources = LocalResources.current
            LaunchedEffect(step) {
                notices.show(
                    when (val outcome = step.outcome) {
                        Outcome.Imported -> resources.getString(R.string.import_done)
                        is Outcome.Added -> resources.getQuantityString(R.plurals.import_added, outcome.count, outcome.count)
                        Outcome.NothingNew -> resources.getString(R.string.import_nothingNew)
                        Outcome.Replaced -> resources.getString(R.string.import_replaced)
                    },
                )
                model.close()
            }
        }
    }
}

@Composable
private fun entries(plan: Plan): String = pluralStringResource(R.plurals.import_fileCount, plan.entryCount, plan.entryCount)

@Composable
private fun BadFile(text: Int, model: ImportViewModel) {
    Dialog(stringResource(R.string.import_badFileTitle), stringResource(text), stringResource(R.string.common_ok), model::close, model::close)
}
