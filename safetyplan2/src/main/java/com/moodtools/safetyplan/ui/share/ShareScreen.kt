package com.moodtools.safetyplan.ui.share

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanFile
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.ChoiceDialog
import com.moodtools.safetyplan.ui.components.Dialog
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.LocalNotices
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.SheetBar
import com.moodtools.safetyplan.ui.components.SmallHeading
import com.moodtools.safetyplan.ui.components.TonalButton
import com.moodtools.safetyplan.ui.components.WordButton
import com.moodtools.safetyplan.ui.components.graphViewModel
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberOpener
import com.moodtools.safetyplan.ui.plan.dateText
import com.moodtools.safetyplan.ui.share.ShareViewModel.Message
import com.moodtools.safetyplan.ui.theme.isLargeText
import java.time.format.FormatStyle

/** Share as text, a PDF, the plan's file for another phone, and importing one. */
@Composable
fun ShareScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val model = graphViewModel { ShareViewModel(it.plan, ShareViewModel.files(context)) { it.launch() } }
    val state by context.graph.plan.state.collectAsStateWithLifecycle()
    val import = rememberImporter()
    val open = rememberOpener()
    var made by rememberSaveable { mutableStateOf<PlanCopy?>(null) }
    var asksToBringBack by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.plan) { model.findPrevious() }

    Page(bar = { SheetBar(stringResource(R.string.share_title), end = { WordButton(stringResource(R.string.common_done), onClose) }) }) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = PagePadding, end = PagePadding, bottom = 32.dp)) {
            if (!state.isLoaded) return@Column
            val hasPlan = !state.plan.isEmpty
            if (hasPlan) Paper(state.plan) else {
                Card(Modifier.padding(bottom = 16.dp), RoundedCornerShape(20.dp)) { Text(stringResource(R.string.share_empty), Modifier.padding(18.dp), style = MaterialTheme.typography.bodyLarge) }
            }
            FilledButton(stringResource(R.string.share_asText), { open(shareText(context)) }, icon = R.drawable.ic_share, enabled = hasPlan)
            TonalButton(stringResource(R.string.share_makePdf), { made = PlanCopy.PDF }, Modifier.fillMaxWidth().padding(top = 8.dp), R.drawable.ic_pdf, hasPlan)

            SmallHeading(stringResource(R.string.share_moveHeading), Modifier.align(Alignment.CenterHorizontally))
            val export = @Composable { modifier: Modifier -> TonalButton(stringResource(R.string.share_export), { made = PlanCopy.FILE }, modifier, enabled = hasPlan) }
            val bringIn = @Composable { modifier: Modifier -> TonalButton(stringResource(R.string.import_button), import, modifier) }
            if (isLargeText()) {
                export(Modifier.fillMaxWidth())
                bringIn(Modifier.fillMaxWidth().padding(top = 8.dp))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    export(Modifier.weight(1f))
                    bringIn(Modifier.weight(1f))
                }
            }
            Text(
                stringResource(R.string.share_fileWarning), Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
            )
            if (model.previous.isNotEmpty()) WordButton(stringResource(R.string.import_restoreButton), { asksToBringBack = true }, Modifier.align(Alignment.CenterHorizontally), isLink = true)
        }
    }

    made?.let { CopyChoices(it, model, open) { made = null } }
    val previous = model.previous
    if (asksToBringBack && previous.size > 1) {
        val choices = previous.map { old -> dateText(old.replacedAt, FormatStyle.MEDIUM) to { asksToBringBack = false; model.bringBack(old) } }
        ChoiceDialog(stringResource(R.string.import_restoreTitle), null, choices, stringResource(R.string.common_cancel)) { asksToBringBack = false }
    } else if (asksToBringBack && previous.size == 1) {
        Dialog(
            stringResource(R.string.import_restoreTitle), stringResource(R.string.import_restoreText, dateText(previous.single().replacedAt)), stringResource(R.string.import_restore),
            { asksToBringBack = false; model.bringBack(previous.single()) }, { asksToBringBack = false }, stringResource(R.string.common_cancel),
        )
    }
    Messages(model)
}

/** What to do with the PDF or the plan's file: save it, share it, or print the PDF. */
@Composable
private fun CopyChoices(copy: PlanCopy, model: ShareViewModel, open: (Intent) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val notices = LocalNotices.current
    val cantOpen = stringResource(R.string.problem_cantOpen)
    val name = if (copy == PlanCopy.PDF) stringResource(R.string.pdf_fileName) + ".pdf" else PlanFile.EXPORT_NAME
    val pdf = { PlanPdf(context, planDocument(context), Paper.of(CrisisResolver.automaticRegion(context.graph.countrySources))) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(copy.mime)) { uri: Uri? ->
        if (uri != null) model.save(copy, uri, pdf)
        onClose()
    }
    val choices = buildList {
        add(stringResource(R.string.share_sendFile) to { model.share(copy, name, pdf, open); onClose() })
        add(
            stringResource(R.string.share_saveFile) to {
                try {
                    saver.launch(name)
                } catch (_: ActivityNotFoundException) {
                    notices.show(cantOpen)
                    onClose()
                }
            },
        )
        if (copy == PlanCopy.PDF && activity != null) add(stringResource(R.string.share_print) to { PlanPrinter(activity, name, planDocument(context)).print(activity); onClose() })
    }
    ChoiceDialog(name, stringResource(R.string.share_fileWarning), choices, stringResource(R.string.common_cancel), onClose)
}

@Composable
private fun Messages(model: ShareViewModel) {
    val notices = LocalNotices.current
    val exported = stringResource(R.string.share_exported)
    val restored = stringResource(R.string.import_restored)
    val message = model.message
    LaunchedEffect(message) {
        if (message == Message.SAVED) notices.show(exported)
        if (message == Message.RESTORED) notices.show(restored)
        if (message == Message.SAVED || message == Message.RESTORED) model.shown()
    }
    val problem = when (message) {
        Message.SAVE_FAILED -> R.string.problem_exportFailed
        Message.PDF_FAILED -> R.string.pdf_failed
        Message.RESTORE_FAILED -> R.string.problem_saveTitle
        else -> return
    }
    Dialog(stringResource(problem), null, stringResource(R.string.common_ok), model::shown, model::shown)
}

/** The plan as it is now, with the numbers of the country in use. [context] is an activity's, for the app's language. */
fun planDocument(context: Context): PlanDocument {
    val graph = context.graph
    val crisis = CrisisResolver.resolve(graph.crisis.data.value, graph.settings.settings.value.country, graph.countrySources)
    return PlanDocument.of(context, graph.plan.state.value.plan, crisis)
}

private fun shareText(context: Context): Intent = Intent.createChooser(
    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.share_subject))
        .putExtra(Intent.EXTRA_TEXT, planDocument(context).asText()),
    null,
)

/** A small picture of the page, for the eye only. Always black on white, and never larger with the text size. */
@Composable
private fun Paper(plan: Plan) {
    val context = LocalContext.current
    val parts = remember(plan) { planDocument(context).sections.filter { it.lines.isNotEmpty() }.take(4) }
    val size = with(LocalDensity.current) { { dp: Int -> dp.dp.toSp() } }
    val text = TextStyle(color = Color(0xFF1C1C1C), fontSize = size(9), lineHeight = size(12))
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 26.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.width(212.dp).shadow(10.dp, RoundedCornerShape(4.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 18.dp)) {
            Text(stringResource(R.string.pdf_title), style = text.copy(fontSize = size(15), lineHeight = size(19), fontWeight = FontWeight.Bold))
            for (part in parts) {
                Text(part.title, Modifier.padding(top = 6.dp), style = text.copy(color = Color(0xFF1C406F), fontWeight = FontWeight.Bold))
                for (line in part.lines.take(4)) Text(line, maxLines = 2, overflow = TextOverflow.Ellipsis, style = text)
            }
        }
    }
}
