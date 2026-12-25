package com.moodtools.safetyplan.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.Launch
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.legacy.LegacyImport
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanProblem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.core.settings.SetupStatus
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.AddRow
import com.moodtools.safetyplan.ui.components.BarIcon
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.Chevron
import com.moodtools.safetyplan.ui.components.ContactActions
import com.moodtools.safetyplan.ui.components.ContactRow
import com.moodtools.safetyplan.ui.components.Dialog
import com.moodtools.safetyplan.ui.components.GroupGap
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.TabBar
import com.moodtools.safetyplan.ui.components.WordButton
import com.moodtools.safetyplan.ui.components.contactName
import com.moodtools.safetyplan.ui.components.graphViewModel
import com.moodtools.safetyplan.ui.components.groupedShape
import com.moodtools.safetyplan.ui.components.leftToRight
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberContactActions
import com.moodtools.safetyplan.ui.components.rememberFeedback
import com.moodtools.safetyplan.ui.theme.OwnText
import com.moodtools.safetyplan.ui.theme.isLargeText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Where the Plan tab leads. */
class PlanLinks(
    val edit: (section: SectionInfo, startsTyping: Boolean) -> Unit,
    val share: () -> Unit,
    val instructions: () -> Unit,
    /** Opens setup where it was left. Null hides the setup row. */
    val setup: (() -> Unit)? = null,
)

/** The Plan tab. Nothing but its bar until the plan has been read ([launch] is null). */
@Composable
fun PlanScreen(launch: Launch?, links: PlanLinks) {
    val model = graphViewModel { PlanViewModel(it.plan, it.drafts, it.settings) }
    val state by model.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        TabBar(stringResource(R.string.plan_title), Modifier.readableWidth()) {
            BarIcon(R.drawable.ic_help, stringResource(R.string.instructions_title), links.instructions)
            BarIcon(R.drawable.ic_share, stringResource(R.string.share_button), links.share)
        }
        if (launch != null && state.isLoaded) PlanList(launch, state.plan, state.problem, model, links)
    }
    if (model.saveFailed) SaveProblem(model::dismissSaveFailed)
}

/** What went wrong and that nothing typed is lost. */
@Composable
fun SaveProblem(onClose: () -> Unit) {
    Dialog(stringResource(R.string.problem_saveTitle), stringResource(R.string.problem_saveText), stringResource(R.string.common_ok), onClose, onClose)
}

@Composable
private fun PlanList(launch: Launch, plan: Plan, problem: PlanProblem?, model: PlanViewModel, links: PlanLinks) {
    val graph = LocalContext.current.graph
    val drafts by graph.drafts.drafts.collectAsStateWithLifecycle()
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val contactActions = rememberContactActions()
    val pickContact = rememberContactPicker { name, phone -> model.add(PlanSection.CONTACTS, name, phone) }
    val import = launch.import as? LegacyImport.Incomplete
    var importClosed by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = PagePadding, end = PagePadding, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(GroupGap),
    ) {
        if (import != null && !importClosed) item(key = "import") { OldPlanNotice(import, { importClosed = true }, Modifier.readableWidth()) }
        if (problem != null) item(key = "problem") { DamagedNotice(problem, model::dismissProblem, Modifier.readableWidth()) }
        if (links.setup != null && (settings.setup == SetupStatus.SKIPPED || settings.setup == SetupStatus.IN_PROGRESS)) {
            item(key = "setup") { SetupRow(settings.setup, links.setup, model::closeSetupRow, Modifier.readableWidth()) }
        }
        for (info in SectionInfo.entries.filter { it.id in drafts }) {
            item(key = "draft-" + info.id) { DraftRow(info, { links.edit(info, false) }, { model.discardDraft(info) }, Modifier.readableWidth()) }
        }
        itemsIndexed(SectionInfo.entries, key = { _, info -> info.id }) { index, info ->
            Card(Modifier.readableWidth(), groupedShape(index, SectionInfo.entries.size)) {
                SectionRow(info, { links.edit(info, false) }) {
                    when {
                        info == SectionInfo.CONTACTS -> Contacts(plan, contactActions, pickContact) { links.edit(info, true) }
                        info.isEmpty(plan) -> EmptySection(info, { model.add(checkNotNull(info.section), it) }, { links.edit(info, true) })
                        else -> OwnLines(info.lines(plan)) { links.edit(info, false) }
                    }
                }
            }
        }
    }
}

/** What a section says, a line each. Contacts read as name and number. */
fun SectionInfo.lines(plan: Plan): List<String> = when (section) {
    null -> if (plan.other.isBlank()) emptyList() else listOf(plan.other)
    PlanSection.CONTACTS -> plan.items(section).map { if (it.text.isBlank() || it.phone == null) it.contactName else it.text + " " + leftToRight(it.phone) }
    else -> plan.items(section).map { it.text }
}

private fun SectionInfo.isEmpty(plan: Plan) = lines(plan).isEmpty()

/** The icon, then the title (tap to edit) over [content]. With large text the icon goes above. */
@Composable
private fun SectionRow(info: SectionInfo, onEdit: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val title = stringResource(info.title)
    val large = isLargeText()
    val icon: @Composable () -> Unit = {
        Icon(painterResource(info.icon), contentDescription = null, Modifier.padding(top = 13.dp).size(if (large) 40.dp else 27.dp), tint = MaterialTheme.colorScheme.primary)
    }
    val body: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.plan_editSection, title), role = Role.Button, onClick = onEdit)
                    .semantics { heading() }.heightIn(min = 52.dp).padding(vertical = 6.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Chevron()
            }
            content()
        }
    }
    if (large) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 18.dp)) {
            icon()
            body(Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 18.dp)) {
            icon()
            Spacer(Modifier.width(19.dp))
            body(Modifier.weight(1f))
        }
    }
}

/** What the person wrote. Tapping it opens the editor too; TalkBack users have the title for that. */
@Composable
private fun OwnLines(lines: List<String>, onEdit: () -> Unit) {
    val space = if (isLargeText()) 9.dp else 4.dp
    Column(Modifier.fillMaxWidth().pointerInput(onEdit) { detectTapGestures { onEdit() } }) {
        for (line in lines) Text(line, Modifier.fillMaxWidth().padding(vertical = space), style = OwnText.line)
    }
}

@Composable
private fun Question(text: String) {
    Text(text, Modifier.padding(bottom = 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun EmptySection(info: SectionInfo, onAdd: (String) -> Unit, onWrite: () -> Unit) {
    Question(stringResource(info.question))
    for (example in info.examples.take(3)) {
        val text = stringResource(example)
        AddRow(text, R.drawable.ic_add, { onAdd(text) })
    }
    AddRow(stringResource(R.string.plan_writeYourOwn), R.drawable.ic_edit, onWrite)
}

@Composable
private fun Contacts(plan: Plan, actions: ContactActions, onPick: () -> Unit, onType: () -> Unit) {
    val contacts = plan.items(PlanSection.CONTACTS)
    if (contacts.isEmpty()) {
        Question(stringResource(R.string.section_contacts_question))
        AddRow(stringResource(R.string.contact_chooseFromPhone), R.drawable.ic_add, onPick)
        AddRow(stringResource(R.string.contact_typeOwn), R.drawable.ic_add, onType)
    }
    for (contact in contacts) ContactRow(contact, actions)
}

/** "Set up my plan" after skipping, "Finish setting up" after leaving partway. The x removes it for good. */
@Composable
private fun SetupRow(status: SetupStatus, onOpen: () -> Unit, onClose: () -> Unit, modifier: Modifier) {
    Card(modifier.padding(bottom = 9.dp)) {
        Row(Modifier.padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                val text = if (status == SetupStatus.SKIPPED) R.string.plan_startSetup else R.string.plan_finishSetup
                Text(stringResource(text), Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Chevron()
            }
            BarIcon(R.drawable.ic_close, stringResource(R.string.plan_removeSetupRow), onClose)
        }
    }
}

@Composable
private fun DraftRow(info: SectionInfo, onContinue: () -> Unit, onDiscard: () -> Unit, modifier: Modifier) {
    Notice(stringResource(R.string.plan_draftTitle, stringResource(info.title)), modifier = modifier) {
        WordButton(stringResource(R.string.plan_draftContinue), onContinue, isLink = true)
        WordButton(stringResource(R.string.plan_draftDiscard), onDiscard, isLink = true)
    }
}

/** 1.x's plan could only be read in part. Shown at every start until all of it has been. */
@Composable
private fun OldPlanNotice(import: LegacyImport.Incomplete, onClose: () -> Unit, modifier: Modifier) {
    val text = stringResource(R.string.problem_oldPlanText) + " " + stringResource(R.string.problem_oldPlanNew)
    Notice(stringResource(R.string.problem_oldPlanTitle), text, modifier, details = {
        // Only when it could not be put in the plan: otherwise it is in the list below.
        if (!import.isSaved) {
            for (info in SectionInfo.entries.filterNot { it.isEmpty(import.readable) }) {
                Text(stringResource(info.title), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
                for (line in info.lines(import.readable)) Text(line, Modifier.padding(vertical = 3.dp), style = OwnText.line)
            }
        }
    }) { WordButton(stringResource(R.string.common_close), onClose, isLink = true) }
}

@Composable
private fun DamagedNotice(problem: PlanProblem, onClose: () -> Unit, modifier: Modifier) {
    when (problem) {
        is PlanProblem.BackupUsed -> Notice(stringResource(R.string.problem_backupUsed, dateText(problem.from)), modifier = modifier) {
            WordButton(stringResource(R.string.common_ok), onClose, isLink = true)
        }
        PlanProblem.Unreadable -> {
            val tellUs = rememberFeedback()
            Notice(stringResource(R.string.problem_planTitle), stringResource(R.string.problem_planText), modifier) {
                WordButton(stringResource(R.string.feedback_action), tellUs, isLink = true)
                WordButton(stringResource(R.string.common_close), onClose, isLink = true)
            }
        }
    }
}

@Composable
private fun Notice(title: String, text: String? = null, modifier: Modifier = Modifier, details: @Composable ColumnScope.() -> Unit = {}, actions: @Composable () -> Unit) {
    Card(modifier.padding(bottom = 9.dp)) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
            if (text != null) Text(text, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            details()
            FlowRow(Modifier.fillMaxWidth(), Arrangement.End) { actions() }
        }
    }
}

/** A date as people write it in the language of the app. */
@Composable
fun dateText(instant: Instant, time: FormatStyle? = null): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = if (time == null) DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) else DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG, time)
    return format.withLocale(locale).format(instant.atZone(ZoneId.systemDefault()))
}
