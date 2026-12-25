package com.moodtools.safetyplan.ui.setup

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.Plan
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.ExampleChips
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.GroupGap
import com.moodtools.safetyplan.ui.components.OutlineButton
import com.moodtools.safetyplan.ui.components.OwnTextField
import com.moodtools.safetyplan.ui.components.SmallHeading
import com.moodtools.safetyplan.ui.components.contactName
import com.moodtools.safetyplan.ui.components.groupedShape
import com.moodtools.safetyplan.ui.components.leftToRight
import com.moodtools.safetyplan.ui.components.typingKeys
import com.moodtools.safetyplan.ui.plan.SectionInfo
import com.moodtools.safetyplan.ui.plan.rememberContactPicker
import com.moodtools.safetyplan.ui.theme.OwnText

@Composable
internal fun graphPlan(): State<Plan> {
    val state = LocalContext.current.graph.plan.state.collectAsStateWithLifecycle()
    return remember { derivedStateOf { state.value.plan } }
}

/** What a step asks for: a list and a field, people, or free text. */
@Composable
internal fun StepContent(info: SectionInfo, model: SetupViewModel, plan: Plan) {
    when (info) {
        SectionInfo.OTHER -> Card { WriteRow(model, isWhole = true) }
        SectionInfo.CONTACTS -> People(plan.items(checkNotNull(info.section)), model)
        else -> Lines(info, plan.items(checkNotNull(info.section)), model)
    }
}

@Composable
private fun Lines(info: SectionInfo, items: List<PlanItem>, model: SetupViewModel) {
    // Lines and Add open and close the space they take.
    Column(Modifier.animateContentSize(), Arrangement.spacedBy(GroupGap)) {
        items.forEachIndexed { index, item -> Card(shape = groupedShape(index, items.size + 1)) { AddedRow(item, model) } }
        Card(shape = groupedShape(items.size, items.size + 1)) { WriteRow(model, isWhole = false) }
    }
    val written = items.map { it.text }.toSet()
    val examples = info.examples.map { stringResource(it) }.filterNot { it in written }
    if (examples.isNotEmpty()) {
        SmallHeading(stringResource(R.string.editor_tapExample), Modifier.padding(top = 4.dp).offset(x = (-12).dp))
        ExampleChips(examples, model::addExample)
    }
}

/** Something already in the plan, with a way to take it out. */
@Composable
private fun AddedRow(item: PlanItem, model: SetupViewModel) {
    Row(Modifier.padding(start = 6.dp, end = 16.dp).heightIn(min = 52.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        val label = stringResource(R.string.editor_removeItem, item.contactName)
        IconButton({ model.remove(item) }, Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_remove), contentDescription = label, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}.padding(vertical = 10.dp)) {
            val phone = item.phone
            Text(if (item.text.isBlank()) leftToRight(item.contactName) else item.text, style = if (phone == null) OwnText.line else OwnText.name)
            if (item.text.isNotBlank() && phone != null) {
                Text(leftToRight(phone), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Puts what is typed into the plan. The most prominent button on the screen while there is something to add. */
@Composable
private fun AddButton(onAdd: () -> Unit, modifier: Modifier) = FilledButton(stringResource(R.string.common_add), onAdd, modifier.fillMaxWidth(), icon = R.drawable.ic_add)

/** The field to write in. [isWhole] is Other: one text of any length, with nothing to add. */
@Composable
private fun WriteRow(model: SetupViewModel, isWhole: Boolean) {
    val colors = MaterialTheme.colorScheme
    val hint = stringResource(R.string.plan_writeYourOwn)
    Column {
        Row(Modifier.padding(start = 6.dp, end = 4.dp).heightIn(min = 52.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_edit), contentDescription = null, Modifier.padding(horizontal = 13.dp).size(22.dp), tint = colors.primary)
            OwnTextField(
                model.typedText, { model.type(text = it) }, hint, Modifier.weight(1f),
                KeyboardOptions(KeyboardCapitalization.Sentences, autoCorrectEnabled = true, imeAction = if (isWhole) ImeAction.Default else ImeAction.Done),
                hint = hint, onEnter = if (isWhole) null else model::addTyped,
            )
        }
        if (model.canAdd) AddButton(model::addTyped, Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp))
    }
}

@Composable
private fun People(contacts: List<PlanItem>, model: SetupViewModel) {
    Column(Modifier.animateContentSize()) {
        if (contacts.isNotEmpty()) {
            Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(GroupGap)) {
                contacts.forEachIndexed { index, contact -> Card(shape = groupedShape(index, contacts.size)) { AddedRow(contact, model) } }
            }
        }
    }
    OutlineButton(stringResource(R.string.contact_chooseFromPhone), rememberContactPicker(model::add), icon = R.drawable.ic_people)
    SmallHeading(stringResource(R.string.contact_orType), Modifier.padding(top = 4.dp).offset(x = (-12).dp))
    Card(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.animateContentSize().padding(16.dp), Arrangement.spacedBy(8.dp)) {
            val style = MaterialTheme.typography.bodyLarge
            val colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline)
            val name = remember { FocusRequester() }
            val number = remember { FocusRequester() }
            val add = {
                model.addTyped()
                name.requestFocus()
                Unit
            }
            OutlinedTextField(
                model.typedText, { model.type(text = it) }, Modifier.fillMaxWidth().focusRequester(name).typingKeys(),
                label = { Text(stringResource(R.string.contact_name)) }, textStyle = style, colors = colors, shape = RoundedCornerShape(8.dp), singleLine = true,
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next), keyboardActions = KeyboardActions { number.requestFocus() },
            )
            OutlinedTextField(
                model.typedPhone, { model.type(phone = it) }, Modifier.fillMaxWidth().focusRequester(number).typingKeys(),
                label = { Text(stringResource(R.string.contact_number)) }, textStyle = style.copy(textDirection = TextDirection.Ltr), colors = colors,
                shape = RoundedCornerShape(8.dp), singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { add() },
            )
            if (model.canAdd) AddButton(add, Modifier.padding(top = 6.dp))
        }
    }
}
