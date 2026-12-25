package com.moodtools.safetyplan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.ui.theme.LocalFillColors
import com.moodtools.safetyplan.ui.theme.OwnText
import com.moodtools.safetyplan.ui.theme.isLargeText

private val ButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)

/**
 * The main thing to do on a screen. Full width unless [modifier] says otherwise. [isSmall] is for bars and dialogs.
 * [isWords] leaves only its words, in blue, while something else is the main thing.
 */
@Composable
fun FilledButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), @DrawableRes icon: Int? = null, enabled: Boolean = true, isSmall: Boolean = false, isWords: Boolean = false,
) {
    val fill = LocalFillColors.current
    val back by animateColorAsState(if (isWords) fill.fill.copy(alpha = 0f) else fill.fill, label = "back")
    val words by animateColorAsState(if (isWords) MaterialTheme.colorScheme.primary else fill.onFill, label = "words")
    Button(
        onClick, modifier.heightIn(min = if (isSmall) 48.dp else 56.dp), enabled, CircleShape,
        ButtonDefaults.buttonColors(containerColor = back, contentColor = words), contentPadding = ButtonPadding,
    ) { ButtonContent(text, icon) }
}

/** Something else to do: pale blue. */
@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick, modifier.heightIn(min = 56.dp), enabled, CircleShape,
        ButtonDefaults.buttonColors(containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer), contentPadding = ButtonPadding,
    ) { ButtonContent(text, icon) }
}

/** A blue outline. */
@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    OutlinedButton(
        onClick, modifier.heightIn(min = 56.dp), enabled, CircleShape,
        ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary), border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary), contentPadding = ButtonPadding,
    ) { ButtonContent(text, icon) }
}

/** Just words: Cancel, Done and the like. [isLink] makes them blue. */
@Composable
fun WordButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, isLink: Boolean = false, enabled: Boolean = true) {
    val color = if (isLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    TextButton(onClick, modifier.heightIn(min = 48.dp), enabled, colors = ButtonDefaults.textButtonColors(contentColor = color)) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun RowScope.ButtonContent(text: String, @DrawableRes icon: Int?) {
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(if (isLargeText()) 30.dp else 22.dp))
        Spacer(Modifier.width(9.dp))
    }
    Text(text, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
}

/** A round button with a blue outline: Call and Text beside a person. [label] says who. */
@Composable
fun RoundButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val large = isLargeText()
    OutlinedIconButton(
        onClick, Modifier.size(if (large) 72.dp else 48.dp), shape = CircleShape, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
    ) {
        Icon(painterResource(icon), contentDescription = label, Modifier.size(if (large) 34.dp else 21.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

/** Examples to tap in an editor and in setup, in the serif the person's own words use. */
@Composable
fun ExampleChips(examples: List<String>, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (example in examples) {
            Surface(
                onClick = { onPick(example) }, Modifier.semantics { role = Role.Button },
                shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 9.dp), Alignment.Center) { Text(example, style = OwnText.example) }
            }
        }
    }
}

/** A blue line to tap in an empty section: add an example, or write your own. With [isOwn] false it is an ordinary button. */
@Composable
fun AddRow(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, isOwn: Boolean = true) {
    Surface(
        onClick, modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(Modifier.heightIn(min = 48.dp).padding(vertical = 6.dp), Arrangement.spacedBy(if (isOwn) 12.dp else 14.dp), Alignment.CenterVertically) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.primary, style = if (isOwn) OwnText.name else MaterialTheme.typography.labelLarge)
        }
    }
}
