package com.moodtools.safetyplan.ui.setup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.ui.components.BarIcon
import com.moodtools.safetyplan.ui.components.CardGroup
import com.moodtools.safetyplan.ui.components.Chevron
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.SideBar
import com.moodtools.safetyplan.ui.components.TonalButton
import com.moodtools.safetyplan.ui.components.WordButton
import com.moodtools.safetyplan.ui.components.graphViewModel
import com.moodtools.safetyplan.ui.components.hasSideBar
import com.moodtools.safetyplan.ui.components.isShort
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.crisis.CountryInUse
import com.moodtools.safetyplan.ui.crisis.rememberCrisis
import com.moodtools.safetyplan.ui.crisis.rememberCrisisWords
import com.moodtools.safetyplan.ui.plan.SaveProblem
import com.moodtools.safetyplan.ui.plan.SectionInfo
import com.moodtools.safetyplan.ui.share.importViewModel
import com.moodtools.safetyplan.ui.share.rememberImporter
import com.moodtools.safetyplan.ui.theme.isLargeText
import java.text.NumberFormat

/** Where setup leads. */
class SetupLinks(
    /** Crisis over setup, which stays as it is underneath. */
    val getHelp: () -> Unit,
    val chooseCountry: () -> Unit,
    /** The Plan tab. */
    val close: () -> Unit,
)

/** "Set up my plan": the first screen, seven steps and the last screen. */
@Composable
fun SetupScreen(links: SetupLinks) {
    val model = graphViewModel { SetupViewModel(it.plan, it.drafts, it.settings, it.scope) }
    val leave = {
        model.leave()
        links.close()
    }
    val focus = LocalFocusManager.current
    BackHandler(enabled = model.step > SetupViewModel.FIRST) {
        focus.clearFocus()
        model.back()
    }
    // A new step starts at its top.
    key(model.step) {
        when (val info = model.info) {
            null -> if (model.step == SetupViewModel.FIRST) FirstScreen(model, links, leave) else LastScreen(model, leave)
            else -> StepScreen(info, model, leave)
        }
    }
    if (model.saveFailed) SaveProblem(model::dismissSaveFailed)
}

@Composable
private fun FirstScreen(model: SetupViewModel, links: SetupLinks, onSkip: () -> Unit) {
    val import = importViewModel()
    val before = remember { import.imports }
    LaunchedEffect(import.imports) {
        if (import.imports > before) {
            model.imported()
            links.close()
        }
    }
    val words = rememberCrisisWords()
    val crisis = rememberCrisis()
    val name: @Composable (Modifier) -> Unit = { Text(stringResource(R.string.common_appName), it.semantics { heading() }, style = MaterialTheme.typography.displaySmall) }
    val about: @Composable () -> Unit = {
        val isTablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
        Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 27.5.sp))
        Text(
            stringResource(if (isTablet) R.string.setup_privacyDevice else R.string.setup_privacy), Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
        )
    }
    SetupPage(
        bar = {},
        bottom = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledButton(stringResource(R.string.setup_start), model::next)
                TonalButton(stringResource(R.string.setup_skipForNow), onSkip)
                WordButton(stringResource(R.string.setup_import), rememberImporter(), Modifier.fillMaxWidth(), isLink = true)
            }
        },
    ) {
        if (isLargeText()) {
            // Help comes straight after the name, so large text never pushes it off the screen.
            name(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp))
            GetHelpCard(words.summary(crisis), links.getHelp)
            Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 14.dp)) { about() }
        } else {
            Column(Modifier.padding(start = 4.dp, end = 4.dp, top = if (isShort()) 8.dp else 64.dp, bottom = 24.dp)) {
                name(Modifier.padding(bottom = 14.dp))
                about()
            }
            GetHelpCard(words.summary(crisis), links.getHelp)
        }
        CountryInUse(words.country(crisis), links.chooseCountry, Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
    }
}

/** "Get help now", with the numbers it leads to. */
@Composable
private fun GetHelpCard(numbers: String?, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val large = isLargeText()
    val icon: @Composable () -> Unit = { Icon(painterResource(R.drawable.ic_call), contentDescription = null, Modifier.size(if (large) 42.dp else 30.dp), tint = colors.primary) }
    val words: @Composable (Modifier) -> Unit = {
        Column(it) {
            Text(stringResource(R.string.setup_getHelp), style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold))
            if (numbers != null) Text(numbers, Modifier.padding(top = 3.dp), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 20.sp))
        }
    }
    Surface(onOpen, Modifier.fillMaxWidth().semantics { role = Role.Button }, shape = RoundedCornerShape(26.dp), color = colors.surfaceContainerLowest, border = BorderStroke(2.dp, colors.primary)) {
        if (large) {
            Column(Modifier.padding(18.dp), Arrangement.spacedBy(8.dp)) { icon(); words(Modifier) }
        } else {
            Row(Modifier.heightIn(min = 84.dp).padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                icon()
                words(Modifier.weight(1f))
                Chevron()
            }
        }
    }
}

@Composable
private fun StepScreen(info: SectionInfo, model: SetupViewModel, onLeave: () -> Unit) {
    val number = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
    val step = number.format(model.step)
    val total = number.format(SectionInfo.entries.size)
    val title = stringResource(info.title)
    val stepLabel = stringResource(R.string.setup_stepOfLabel, step, total)
    val plan by graphPlan()
    val focus = LocalFocusManager.current
    val go = { move: () -> Unit ->
        focus.clearFocus()
        move()
    }
    SetupPage(
        bar = {
            StepBar({ go(model::back) }, end = { BarIcon(R.drawable.ic_close, stringResource(R.string.setup_leave), onLeave) }, step = {
                Text(
                    stringResource(R.string.setup_stepOf, step, total), Modifier.padding(horizontal = 8.dp).semantics { contentDescription = stepLabel },
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
                )
            })
        },
        bottom = {
            // Add is the only filled button while something is typed. Next is only words then, and still keeps the entry.
            FilledButton(stringResource(R.string.common_next), { go(model::next) }, isWords = model.canAdd)
        },
        modifier = Modifier.semantics { paneTitle = "$stepLabel. $title" },
    ) {
        StepHeading(title, info.icon)
        Text(stringResource(info.question), Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 18.dp), style = MaterialTheme.typography.bodyLarge)
        StepContent(info, model, plan)
    }
}

@Composable
private fun LastScreen(model: SetupViewModel, onOpen: () -> Unit) {
    val plan by graphPlan()
    SetupPage(
        bar = { StepBar(model::back) },
        bottom = { FilledButton(stringResource(R.string.setup_openPlan), onOpen) },
    ) {
        StepHeading(stringResource(if (plan.isEmpty) R.string.setup_doneTitleEmpty else R.string.setup_doneTitle), null)
        CardGroup(
            listOf(
                R.drawable.ic_plan to if (plan.isEmpty) R.string.setup_doneFindEmpty else R.string.setup_doneFind,
                R.drawable.ic_edit to R.string.setup_doneEdit,
                R.drawable.ic_share to R.string.setup_doneShare,
            ).map { (icon, text) -> { Tip(icon, stringResource(text)) } },
            Modifier.padding(top = 18.dp),
        )
    }
}

@Composable
private fun Tip(icon: Int, text: String) {
    Row(Modifier.heightIn(min = 72.dp).padding(horizontal = 18.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun StepHeading(title: String, icon: Int?) {
    val large = isLargeText()
    val image: @Composable () -> Unit = {
        if (icon != null) Icon(painterResource(icon), contentDescription = null, Modifier.size(if (large) 42.dp else 31.dp), tint = MaterialTheme.colorScheme.primary)
    }
    val text: @Composable () -> Unit = { Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium) }
    if (large) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) { image(); text() }
    } else {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), Arrangement.spacedBy(12.dp)) { image(); text() }
    }
}

/** Back at the start, where every screen has it, and [end] on the other side. */
@Composable
private fun StepBar(onBack: () -> Unit, step: @Composable () -> Unit = {}, end: @Composable () -> Unit = {}) {
    val back: @Composable () -> Unit = { BarIcon(R.drawable.ic_arrow_back, stringResource(R.string.common_back), onBack) }
    if (hasSideBar()) {
        SideBar({ back(); step() }, end)
        return
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        back()
        Row(Modifier.weight(1f)) { step() }
        end()
    }
}

/** [content] scrolls between [bar] and [bottom]. On a phone on its side [bottom] scrolls too, for want of height. */
@Composable
private fun SetupPage(bar: @Composable () -> Unit, bottom: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val isShort = isShort()
    Page(bar) {
        Column(modifier.weight(1f).verticalScroll(rememberScrollState()).readableWidth()) {
            Column(Modifier.padding(start = PagePadding, end = PagePadding, bottom = 20.dp), content = content)
            if (isShort) Column(Modifier.padding(horizontal = PagePadding, vertical = 10.dp)) { bottom() }
        }
        if (!isShort) Column(Modifier.readableWidth().padding(horizontal = PagePadding, vertical = 10.dp)) { bottom() }
    }
}
