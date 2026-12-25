package com.moodtools.safetyplan.ui.plan

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.BuildConfig
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.ui.components.BackBar
import com.moodtools.safetyplan.ui.components.CardGroup
import com.moodtools.safetyplan.ui.components.Page
import com.moodtools.safetyplan.ui.components.PagePadding
import com.moodtools.safetyplan.ui.components.SmallHeading
import com.moodtools.safetyplan.ui.components.pageKeys
import com.moodtools.safetyplan.ui.components.readableWidth
import com.moodtools.safetyplan.ui.components.rememberOpener

const val PRIVACY_POLICY = "https://suicidesafetyplan.app/privacy.html"

/** How to use the plan, and three ways to fill it in. The privacy policy and the version are at the end. */
@Composable
fun InstructionsScreen(onClose: () -> Unit) {
    Page(bar = { BackBar(stringResource(R.string.instructions_title), onClose) }) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().pageKeys(scroll).verticalScroll(scroll).readableWidth().padding(start = PagePadding, end = PagePadding, bottom = 32.dp)) {
            Text(stringResource(R.string.instructions_intro), Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 20.dp), style = MaterialTheme.typography.bodyLarge)
            CardGroup(listOf { Passage(R.string.instructions_useTitle, R.string.instructions_useText) })
            SmallHeading(stringResource(R.string.instructions_fillTitle))
            CardGroup(
                listOf(
                    { Passage(R.string.instructions_therapistTitle, R.string.instructions_therapistText) },
                    { Passage(R.string.instructions_lineTitle, R.string.instructions_lineText) },
                    { Passage(R.string.instructions_aloneTitle, R.string.instructions_aloneText) },
                ),
            )
            About()
        }
    }
}

@Composable
private fun Passage(title: Int, text: Int) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
        Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun About() {
    val open = rememberOpener()
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Box(
            Modifier.clickable(onClickLabel = stringResource(R.string.guide_opensBrowser), role = Role.Button) { open(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) }
                .heightIn(min = 48.dp).padding(horizontal = 16.dp),
            Alignment.Center,
        ) { Text(stringResource(R.string.common_privacyPolicy), color = quiet, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
        Text(stringResource(R.string.common_version, BuildConfig.VERSION_NAME), color = quiet, style = MaterialTheme.typography.bodyMedium)
    }
}
