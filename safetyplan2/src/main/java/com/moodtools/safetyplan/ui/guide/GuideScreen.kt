package com.moodtools.safetyplan.ui.guide

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.plan.PlanSection
import com.moodtools.safetyplan.graph
import com.moodtools.safetyplan.ui.components.BackBar
import com.moodtools.safetyplan.ui.components.CardGroup
import com.moodtools.safetyplan.ui.components.CardRow
import com.moodtools.safetyplan.ui.components.ContactRow
import com.moodtools.safetyplan.ui.components.FilledButton
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.TabBar
import com.moodtools.safetyplan.ui.components.pageKeys
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberContactActions
import com.moodtools.safetyplan.ui.components.rememberOpener
import com.moodtools.safetyplan.ui.theme.OwnText
import com.moodtools.safetyplan.ui.theme.OwnWords
import java.text.NumberFormat

@Composable
private fun rememberGuide(): List<Article> {
    val resources = LocalResources.current
    return remember(LocalConfiguration.current.locales) { Guide.load(resources) }
}

/** The Guide tab: a list of pages to read. */
@Composable
fun GuideScreen(onOpen: (id: String) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TabBar(stringResource(R.string.guide_title), Modifier.readableWidth())
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).readableWidth().padding(start = PagePadding, end = PagePadding, bottom = 16.dp)) {
            val style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
            CardGroup(rememberGuide().map { article -> { CardRow(article.title, icon(article.id), { onOpen(article.id) }, style = style) } })
        }
    }
}

private fun icon(id: String): Int = when (id) {
    "overview" -> R.drawable.ic_eye
    "coping" -> R.drawable.ic_coping
    "recovering" -> R.drawable.ic_arrow_up
    "safetyPlan" -> R.drawable.ic_plan
    "suicidePrevention" -> R.drawable.ic_supporting
    "environment" -> R.drawable.ic_environment
    "resources" -> R.drawable.ic_globe
    else -> R.drawable.ic_guide
}

/** One page, with the person's own lines where they help. */
@Composable
fun ArticleScreen(id: String, onOpenCrisis: () -> Unit, onBack: () -> Unit) {
    val article = rememberGuide().firstOrNull { it.id == id }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.readableWidth()) { BackBar(article?.title.orEmpty(), onBack, isInPage = false) }
        if (article == null) return
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().pageKeys(scroll).verticalScroll(scroll).readableWidth().padding(start = 22.dp, end = 22.dp, bottom = 32.dp)) {
            Text(article.headline, Modifier.padding(bottom = 14.dp).semantics { heading() }, style = MaterialTheme.typography.headlineLarge.copy(fontFamily = OwnWords))
            for (block in article.blocks) BlockView(block, onOpenCrisis)
        }
    }
}

@Composable
private fun BlockView(block: Block, onOpenCrisis: () -> Unit) {
    val reading = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 29.5.sp)
    when (block) {
        is Block.Paragraph -> Text(block.text, Modifier.padding(bottom = 14.dp), style = reading)
        is Block.Heading -> Text(
            block.text, Modifier.padding(top = 10.dp, bottom = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = OwnWords, fontSize = 23.sp, fontWeight = FontWeight.SemiBold),
        )
        is Block.Bullets -> Items(block.items.map { "•" to it }, readsMark = false)
        is Block.Numbered -> {
            val numbers = NumberFormat.getIntegerInstance(LocalConfiguration.current.locales[0])
            Items(block.items.mapIndexed { index, text -> numbers.format(index + 1) + "." to text }, readsMark = true)
        }
        is Block.Note -> Text(
            block.text, Modifier.padding(top = 10.dp, bottom = 14.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
        )
        is Block.Link -> WebLink(block)
        is Block.OwnPlan -> FromYourPlan(block.section)
        Block.OpenCrisis -> FilledButton(stringResource(R.string.guide_openCrisis), onOpenCrisis, Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 16.dp))
    }
}

@Composable
private fun Items(items: List<Pair<String, String>>, readsMark: Boolean) {
    val reading = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, lineHeight = 28.sp)
    Column(Modifier.padding(top = 2.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
        for ((mark, text) in items) {
            Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp)) {
                Text(mark, Modifier.widthIn(min = 16.dp).then(if (readsMark) Modifier else Modifier.clearAndSetSemantics {}), color = MaterialTheme.colorScheme.primary, style = reading)
                Text(text, Modifier.weight(1f), style = reading)
            }
        }
    }
}

@Composable
private fun WebLink(link: Block.Link) {
    val open = rememberOpener()
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.guide_opensBrowser), role = Role.Button) { open(Intent(Intent.ACTION_VIEW, Uri.parse(link.url))) }
            .heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_globe), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Text(
            link.text, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Medium),
        )
    }
}

/** Nothing when the section is empty. People can be called and texted from here too. */
@Composable
private fun FromYourPlan(section: PlanSection) {
    val state by LocalContext.current.graph.plan.state.collectAsStateWithLifecycle()
    val items = state.plan.items(section)
    if (items.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val actions = rememberContactActions()
    Surface(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp), RoundedCornerShape(28.dp), colors.secondaryContainer, colors.onSecondaryContainer) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(stringResource(R.string.guide_fromYourPlan), Modifier.padding(bottom = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            for (item in items) {
                if (section == PlanSection.CONTACTS) ContactRow(item, actions)
                else Text(item.text, Modifier.padding(vertical = 4.dp), style = OwnText.line.copy(fontSize = 22.sp, lineHeight = 28.sp))
            }
        }
    }
}
