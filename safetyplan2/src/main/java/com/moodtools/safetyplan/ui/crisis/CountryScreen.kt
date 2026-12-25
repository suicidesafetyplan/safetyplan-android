package com.moodtools.safetyplan.ui.crisis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.BackBar
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.typingKeys
import kotlinx.coroutines.launch

/** Which country's numbers to show. It never changes the language. */
@Composable
fun CountryScreen(onClose: () -> Unit) {
    val graph = LocalContext.current.graph
    val data by graph.crisis.data.collectAsStateWithLifecycle()
    val words = rememberCrisisWords()
    val current = rememberCrisis().entry?.id
    // The one in use when the list opened stays first, so nothing moves while someone reads.
    val first = rememberSaveable { current.orEmpty() }
    val options = remember(data, words) { CountrySearch.options(data, words, first) }
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(options, query) { CountrySearch.find(options, query) }
    val list = rememberLazyListState()
    var shownQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query != shownQuery) list.scrollToItem(0)
        shownQuery = query
    }

    Page(bar = { BackBar(stringResource(R.string.country_title), onClose) }) {
        LazyColumn(Modifier.fillMaxSize().selectableGroup(), list, PaddingValues(start = PagePadding, end = PagePadding, top = 4.dp, bottom = 32.dp)) {
            item(key = "search") { SearchField(query, { query = it }, Modifier.readableWidth()) }
            if (query.isBlank()) item(key = "explain") { // Not while searching: what is found comes in its place, above the keyboard.
                Text(
                    stringResource(R.string.country_explain), Modifier.readableWidth().padding(start = 8.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (found.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.country_noResults), Modifier.readableWidth().padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(found, key = { it.id }) { option ->
                CountryRow(option.name, option.id == current, {
                    graph.scope.launch { graph.settings.chooseCountry(CountrySearch.stored(option.id, data, graph.countrySources)) }
                    onClose()
                }, Modifier.readableWidth())
            }
        }
    }
}

@Composable
private fun CountryRow(name: String, isSelected: Boolean, onChoose: () -> Unit, modifier: Modifier) {
    Row(
        modifier.selectable(isSelected, role = Role.RadioButton, onClick = onChoose).heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 6.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        RadioButton(isSelected, onClick = null)
        Text(name, Modifier.weight(1f), fontWeight = if (isSelected) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun SearchField(query: String, onType: (String) -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(R.string.country_search)
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val interactions = remember { MutableInteractionSource() }
    val isFocused by interactions.collectIsFocusedAsState()
    Surface(modifier, CircleShape, colors.surfaceContainer, border = if (isFocused) BorderStroke(2.dp, colors.primary) else null) {
        BasicTextField(
            query, onType, Modifier.fillMaxWidth().typingKeys(onEnter = { focus.moveFocus(FocusDirection.Next) }).semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), singleLine = true, interactionSource = interactions,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions { keyboard?.hide() }, cursorBrush = SolidColor(colors.primary),
        ) { field ->
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, Modifier.clearAndSetSemantics {}, color = colors.onSurfaceVariant, maxLines = 1, style = MaterialTheme.typography.bodyLarge)
                    field()
                }
            }
        }
    }
}
