package com.moodtools.safetyplan.ui.crisis

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CountrySuggestion
import com.moodtools.safetyplan.core.crisis.CrisisLine
import com.moodtools.safetyplan.core.crisis.CrisisResolution
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.core.phone.PhoneIntents
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.AddRow
import com.moodtools.safetyplan.ui.components.BackBar
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.CardGroup
import com.moodtools.safetyplan.ui.components.CardRow
import com.moodtools.safetyplan.ui.components.ContactRow
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.OutlineButton
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.SmallHeading
import com.moodtools.safetyplan.ui.components.TabBar
import com.moodtools.safetyplan.ui.components.TonalButton
import com.moodtools.safetyplan.ui.components.countryName
import com.moodtools.safetyplan.ui.components.open
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberContactActions
import com.moodtools.safetyplan.ui.components.rememberFeedback
import com.moodtools.safetyplan.ui.components.rememberOpener
import com.moodtools.safetyplan.ui.plan.SaveProblem
import com.moodtools.safetyplan.ui.plan.rememberContactPicker
import com.moodtools.safetyplan.ui.theme.isLargeText
import kotlinx.coroutines.launch

/** Where Crisis leads. */
class CrisisLinks(
    val chooseCountry: () -> Unit,
    /** Opens the Contacts editor, to type the first one. Null leaves the empty contacts out. */
    val typeContact: (() -> Unit)? = null,
)

/** The Crisis tab. */
@Composable
fun CrisisScreen(links: CrisisLinks) {
    Column(Modifier.fillMaxSize()) {
        TabBar(stringResource(R.string.crisis_title), Modifier.readableWidth())
        Numbers(links)
    }
}

/** Crisis opened over another screen, which Back returns to as it was: "Get help now" in setup. */
@Composable
fun CrisisPage(links: CrisisLinks, backLabel: String, onBack: () -> Unit) {
    Page(bar = { BackBar(stringResource(R.string.crisis_title), onBack, backLabel) }) { Numbers(links) }
}

/** The numbers to show now. Asked again whenever the screen comes back: the phone may have a new SIM or be abroad. */
@Composable
fun rememberCrisis(): CrisisResolution {
    val graph = LocalContext.current.graph
    val data by graph.crisis.data.collectAsStateWithLifecycle()
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    return remember(data, settings.country, rememberReturns()) { CrisisResolver.resolve(data, settings.country, graph.countrySources) }
}

@Composable
private fun rememberReturns(): Int {
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        returns += 1
        onPauseOrDispose {}
    }
    return returns
}

/** Everything on Crisis, most urgent first. All of it is on the phone already: nothing here waits for the internet. */
@Composable
private fun Numbers(links: CrisisLinks) {
    val context = LocalContext.current
    val words = rememberCrisisWords()
    val crisis = rememberCrisis()
    val cards = remember(crisis) { crisis.cards }
    val country = words.country(crisis)
    val returns = rememberReturns()
    val phone = remember(returns) { PhoneAbilities(PhoneIntents.canCall(context), PhoneIntents.canText(context)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = PagePadding, end = PagePadding, bottom = 24.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CountryQuestion(crisis, words, returns, links.chooseCountry)
            if (country != null) {
                EmergencyNumbers(crisis.emergency, country, words, phone.canCall)
                if (!phone.canCall) Note(stringResource(R.string.crisis_cantCall)) // Once, for every number below too.
                if (cards.main.isNotEmpty()) MainLineCard(cards.main, words, phone) else NoLineCard(country)
                if (cards.text.isNotEmpty()) TextLineCard(cards.text, words, phone)
            }
        }
        // With a helpline to call, the person's own people come before the other lines. Without one, every line is needed at once.
        if (cards.main.isEmpty()) MoreLines(crisis, cards.more, words, phone)
        YourContacts(links.typeContact)
        if (cards.main.isNotEmpty()) MoreLines(crisis, cards.more, words, phone)
        InPerson()
        Footer(country, links.chooseCountry)
    }
}

/** The country's other helplines, and its numbers in another language (Belgium). */
@Composable
private fun MoreLines(crisis: CrisisResolution, lines: List<CrisisLine>, words: CrisisWords, phone: PhoneAbilities) {
    if (lines.isNotEmpty()) {
        SmallHeading(stringResource(R.string.crisis_moreLines))
        CardGroup(lines.map { line -> { OtherLine(line, words, phone) } })
    }
    val graph = LocalContext.current.graph
    if (crisis.otherLanguages.isNotEmpty()) {
        CardGroup(
            crisis.otherLanguages.map { entry ->
                {
                    CardRow(stringResource(R.string.country_inUse, words.country(entry)), R.drawable.ic_globe, {
                        graph.scope.launch { graph.settings.chooseCountry(entry.id) }
                    })
                }
            },
            Modifier.padding(top = 12.dp),
        )
    }
}

/** "Are you in Spain?", asked once per country, or a request to choose one when the phone doesn't know its own. */
@Composable
private fun CountryQuestion(crisis: CrisisResolution, words: CrisisWords, returns: Int, onChoose: () -> Unit) {
    val graph = LocalContext.current.graph
    val data by graph.crisis.data.collectAsStateWithLifecycle()
    val settings by graph.settings.settings.collectAsStateWithLifecycle()
    val zone = remember(returns) { CountrySuggestion.phoneZoneRegion() }
    val suggested = CountrySuggestion.suggest(data, zone, crisis.region, settings.askedCountries)
    val current = words.country(crisis)
    if (suggested == null && current != null) return

    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest, border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp)) {
            val name = suggested?.let { countryName(it, words.locale) }
            val title = if (name == null) stringResource(R.string.country_choose) else stringResource(R.string.country_suggestTitle, name)
            val text = if (name == null || current == null) stringResource(R.string.country_chooseText) else stringResource(R.string.country_suggestText, name, current)
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(text, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            if (suggested != null && name != null) {
                val answer = { accepted: Boolean ->
                    val automatic = CrisisResolver.automaticRegion(graph.countrySources)
                    graph.scope.launch { graph.settings.update { CountrySuggestion.answered(it, suggested, accepted, automatic) } }
                    Unit
                }
                FilledButton(stringResource(R.string.country_suggestYes, name), { answer(true) })
                if (current != null) TonalButton(stringResource(R.string.country_suggestNo, current), { answer(false) })
            }
            if (current == null) {
                if (suggested == null) FilledButton(stringResource(R.string.country_choose), onChoose) else TonalButton(stringResource(R.string.country_choose), onChoose)
                FindAHelpline()
            }
        }
    }
}

/** No line for everyone here. Never another country's number: a list of helplines around the world instead. */
@Composable
private fun NoLineCard(country: String) {
    Card {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.crisis_noLineTitle, country), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.crisis_noLineText), Modifier.padding(bottom = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
            )
            FindAHelpline()
        }
    }
}

@Composable
private fun FindAHelpline() {
    val open = rememberOpener()
    OutlineButton(stringResource(R.string.crisis_openFindahelpline), { open(Intent(Intent.ACTION_VIEW, Uri.parse(CrisisResolution.FIND_A_HELPLINE))) }, icon = R.drawable.ic_globe)
}

/** The people in the plan who have a number, the same rows as on Plan. */
@Composable
private fun YourContacts(onType: (() -> Unit)?) {
    val graph = LocalContext.current.graph
    val state by graph.plan.state.collectAsStateWithLifecycle()
    if (!state.isLoaded) return
    val contacts = state.plan.items(PlanSection.CONTACTS).filter { it.phone != null }
    if (contacts.isEmpty() && onType == null) return
    val actions = rememberContactActions()
    SmallHeading(stringResource(R.string.crisis_contacts))
    Card {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
            for (contact in contacts) ContactRow(contact, actions)
            if (contacts.isEmpty() && onType != null) FirstContact(onType)
        }
    }
}

@Composable
private fun FirstContact(onType: () -> Unit) {
    val graph = LocalContext.current.graph
    var saveFailed by remember { mutableStateOf(false) }
    val pick = rememberContactPicker { name, phone ->
        graph.scope.launch { if (!graph.plan.add(PlanItem(PlanSection.CONTACTS, name, phone)).isSaved) saveFailed = true }
    }
    Text(
        stringResource(R.string.section_contacts_question), Modifier.padding(top = 6.dp, bottom = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
    )
    AddRow(stringResource(R.string.contact_chooseFromPhone), R.drawable.ic_add, pick)
    AddRow(stringResource(R.string.contact_typeOwn), R.drawable.ic_add, onType)
    if (saveFailed) SaveProblem { saveFailed = false }
}

@Composable
private fun InPerson() {
    val context = LocalContext.current
    val openWeb = rememberOpener()
    val search = { words: Int ->
        val query = Uri.encode(context.getString(words))
        // A maps app, or the same search in the browser.
        if (!context.open(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$query")))) {
            openWeb(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$query")))
        }
    }
    SmallHeading(stringResource(R.string.crisis_goInPerson))
    CardGroup(
        listOf(
            { CardRow(stringResource(R.string.crisis_findUrgentCare), R.drawable.ic_location, { search(R.string.crisis_mapUrgentCare) }) },
            { CardRow(stringResource(R.string.crisis_findEmergencyDepartment), R.drawable.ic_hospital, { search(R.string.crisis_mapEmergencyDepartment) }) },
        ),
    )
}

@Composable
private fun Footer(country: String?, onChange: () -> Unit) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
        CountryInUse(country, onChange)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        val question = stringResource(R.string.feedback_question)
        val action = stringResource(R.string.feedback_action)
        FootRow(R.drawable.ic_mail, rememberFeedback()) {
            Text(
                buildAnnotatedString {
                    append("$question ")
                    pushStyle(SpanStyle(MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold))
                    append(action)
                },
                Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/** "Numbers for Spain" and Change: also on setup's first screen. */
@Composable
fun CountryInUse(country: String?, onChange: () -> Unit, modifier: Modifier = Modifier) {
    FootRow(R.drawable.ic_globe, onChange, modifier) {
        val text = if (country == null) stringResource(R.string.country_choose) else stringResource(R.string.country_inUse, country)
        // Change goes under the country when they don't fit beside each other.
        FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, Arrangement.spacedBy(4.dp)) {
            Text(
                buildAnnotatedString {
                    append(text)
                    val start = country?.let(text::indexOf) ?: -1
                    if (country != null && start >= 0) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, start + country.length)
                },
                Modifier.padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge,
            )
            if (country != null) Text(stringResource(R.string.common_change), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun FootRow(icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(if (isLargeText()) 34.dp else 24.dp))
        content()
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge)
}
