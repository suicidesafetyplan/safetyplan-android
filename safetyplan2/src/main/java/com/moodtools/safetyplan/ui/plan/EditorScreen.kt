package com.moodtools.safetyplan.ui.plan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.DraftLine
import com.moodtools.safetyplan.ui.components.AddRow
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.Dialog
import com.moodtools.safetyplan.ui.components.ExampleChips
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.GroupGap
import com.moodtools.safetyplan.ui.components.LocalNotices
import com.moodtools.safetyplan.ui.components.OutlineButton
import com.moodtools.safetyplan.ui.components.OwnTextField
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.ReorderHandle
import com.moodtools.safetyplan.ui.components.ReorderState
import com.moodtools.safetyplan.ui.components.SheetBar
import com.moodtools.safetyplan.ui.components.SmallHeading
import com.moodtools.safetyplan.ui.components.TonalButton
import com.moodtools.safetyplan.ui.components.WordButton
import com.moodtools.safetyplan.ui.components.graphViewModel
import com.moodtools.safetyplan.ui.components.groupedShape
import com.moodtools.safetyplan.ui.components.moveActions
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberReorderState
import com.moodtools.safetyplan.ui.components.reorderable
import com.moodtools.safetyplan.ui.components.typingKeys

/** Editing one section: Cancel throws the changes away, Save keeps them. */
@Composable
fun EditorScreen(info: SectionInfo, startsTyping: Boolean, onClose: () -> Unit) {
    val model = graphViewModel { EditorViewModel(info, startsTyping, it.plan, it.drafts, it.scope) { it.launch() } }
    EditorScreen(model, onClose)
}

@Composable
internal fun EditorScreen(model: EditorViewModel, onClose: () -> Unit) {
    val notices = LocalNotices.current
    val saved = stringResource(R.string.common_saved)
    LaunchedEffect(model.end) {
        if (model.end == EditorViewModel.End.SAVED) notices.show(saved)
        if (model.end != null) onClose()
    }
    var asksToDiscard by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = model.hasChanges) { asksToDiscard = true }

    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Page(bar = {
        SheetBar(
            stringResource(model.info.title),
            start = { WordButton(stringResource(R.string.common_cancel), model::cancel) },
            end = { FilledButton(stringResource(R.string.common_save), model::save, Modifier, enabled = model.isReady && !model.isSaving, isSmall = true) },
        )
    }) {
        Column(
            Modifier.fillMaxSize().onGloballyPositioned { viewport = it }.verticalScroll(scroll).readableWidth()
                .padding(start = PagePadding, end = PagePadding, bottom = 32.dp),
        ) {
            Text(stringResource(model.info.question), Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 16.dp), style = MaterialTheme.typography.bodyLarge)
            if (!model.isReady) return@Column
            if (model.isRestored) {
                Card(Modifier.padding(bottom = 12.dp), RoundedCornerShape(20.dp)) {
                    Text(
                        stringResource(R.string.editor_draftRestored), Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            val reorder = rememberReorderState({ model.lines.map { it.id } }, if (model.info == SectionInfo.CONTACTS) ContactGap else GroupGap, scroll, { viewport }, model::move)
            when (model.info) {
                SectionInfo.OTHER -> Notes(model.other, model::typeOther)
                SectionInfo.CONTACTS -> ContactLines(model, reorder)
                else -> TextLines(model, reorder)
            }
        }
    }

    if (model.saveFailed) SaveProblem(model::dismissSaveFailed)
    if (asksToDiscard) {
        Dialog(
            stringResource(R.string.editor_discardTitle), null, stringResource(R.string.editor_discard), { asksToDiscard = false; model.cancel() },
            { asksToDiscard = false }, stringResource(R.string.editor_keepEditing),
        )
    }
}

private val ContactGap = 10.dp

@Composable
private fun TextLines(model: EditorViewModel, reorder: ReorderState) {
    val count = model.lines.size
    Column(verticalArrangement = Arrangement.spacedBy(GroupGap)) {
        model.lines.forEachIndexed { index, line ->
            key(line.id) {
                Card(Modifier.reorderable(reorder, line.id), groupedShape(index, count + 1)) {
                    Row(Modifier.padding(start = 6.dp, end = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                        RemoveButton(line, model, R.drawable.ic_remove)
                        LineField(line, index, count, model, Modifier.weight(1f))
                        Handle(line, index, count, model, reorder)
                    }
                }
            }
        }
        Card(shape = groupedShape(count, count + 1)) {
            AddRow(stringResource(R.string.editor_addAnother), R.drawable.ic_add, model::addLine, Modifier.padding(horizontal = 18.dp, vertical = 2.dp), isOwn = false)
        }
    }
    val written = model.lines.map { it.text.trim() }.toSet()
    val examples = model.info.examples.map { stringResource(it) }.filterNot { it in written }
    if (examples.isNotEmpty()) {
        SmallHeading(stringResource(R.string.editor_tapExample), Modifier.padding(top = 4.dp).offset(x = (-12).dp))
        ExampleChips(examples, { model.add(it) })
    }
}

@Composable
private fun LineField(line: DraftLine, index: Int, count: Int, model: EditorViewModel, modifier: Modifier) {
    val label = stringResource(R.string.editor_itemLabel, (index + 1).toString())
    val keyboard = LocalSoftwareKeyboardController.current
    OwnTextField(
        line.text, { model.type(line.id, text = it) }, label,
        modifier.focusWhenAsked(line.id, model).moveActions(index > 0, index < count - 1) { model.move(line.id, it) },
        KeyboardOptions(KeyboardCapitalization.Sentences, autoCorrectEnabled = true, imeAction = ImeAction.Next), onDeleteEmpty = { model.removeBackwards(line.id) },
    ) { if (!model.next(line.id)) keyboard?.hide() }
}

@Composable
private fun ContactLines(model: EditorViewModel, reorder: ReorderState) {
    val pick = rememberContactPicker { name, phone -> model.add(name, phone.orEmpty()) }
    OutlineButton(stringResource(R.string.contact_chooseFromPhone), pick, icon = R.drawable.ic_people)
    Column(Modifier.padding(top = 16.dp, bottom = 14.dp), Arrangement.spacedBy(ContactGap)) {
        val count = model.lines.size
        model.lines.forEachIndexed { index, line ->
            key(line.id) {
                Card(Modifier.reorderable(reorder, line.id), RoundedCornerShape(20.dp)) {
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 14.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) { ContactFields(line, index, model) }
                        Column {
                            RemoveButton(line, model, R.drawable.ic_close)
                            Handle(line, index, count, model, reorder)
                        }
                    }
                }
            }
        }
    }
    TonalButton(stringResource(R.string.editor_addAnother), model::addLine, icon = R.drawable.ic_add)
}

@Composable
private fun ContactFields(line: DraftLine, index: Int, model: EditorViewModel) {
    val position = (index + 1).toString()
    val colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline)
    val style = MaterialTheme.typography.bodyLarge
    val focus = LocalFocusManager.current
    val nameLabel = stringResource(R.string.contact_nameLabel, position)
    OutlinedTextField(
        line.text, { model.type(line.id, text = it) },
        Modifier.fillMaxWidth().focusWhenAsked(line.id, model).typingKeys(onEnter = { focus.moveFocus(FocusDirection.Next) }),
        label = { Text(stringResource(R.string.contact_name), Modifier.semantics { contentDescription = nameLabel }) }, textStyle = style, colors = colors,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), shape = RoundedCornerShape(8.dp),
    )
    val numberLabel = stringResource(R.string.contact_numberLabel, position)
    OutlinedTextField(
        line.phone, { model.type(line.id, phone = it) }, Modifier.fillMaxWidth().typingKeys(),
        label = { Text(stringResource(R.string.contact_number), Modifier.semantics { contentDescription = numberLabel }) },
        textStyle = style.copy(textDirection = TextDirection.Ltr), colors = colors, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
        shape = RoundedCornerShape(8.dp),
    )
}

@Composable
private fun Notes(text: String, onType: (String) -> Unit) {
    val label = stringResource(R.string.editor_notesLabel)
    Card(shape = RoundedCornerShape(26.dp)) {
        OwnTextField(
            text, onType, label, Modifier.fillMaxWidth().heightIn(min = 220.dp).padding(horizontal = 18.dp),
            KeyboardOptions(KeyboardCapitalization.Sentences, autoCorrectEnabled = true), padding = 18.dp,
        )
    }
}

@Composable
private fun RemoveButton(line: DraftLine, model: EditorViewModel, icon: Int) {
    val label = if (line.isBlank) stringResource(R.string.editor_removeEmptyItem) else stringResource(R.string.editor_removeItem, line.label)
    val mode = LocalInputModeManager.current
    IconButton({ model.remove(line.id, goesOn = mode.inputMode == InputMode.Keyboard) }, Modifier.size(48.dp)) {
        Icon(painterResource(icon), contentDescription = label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Handle(line: DraftLine, index: Int, count: Int, model: EditorViewModel, reorder: ReorderState) {
    val label = if (line.isBlank) stringResource(R.string.editor_moveEmptyItem) else stringResource(R.string.editor_moveItem, line.label)
    ReorderHandle(reorder, line.id, label, index > 0, index < count - 1) { model.move(line.id, it) }
}

private val DraftLine.label: String get() = text.ifBlank { phone }

@Composable
private fun Modifier.focusWhenAsked(id: String, model: EditorViewModel): Modifier {
    val focus = remember { FocusRequester() }
    if (model.focusId == id) LaunchedEffect(id) {
        focus.requestFocus()
        model.focused()
    }
    return focusRequester(focus)
}
