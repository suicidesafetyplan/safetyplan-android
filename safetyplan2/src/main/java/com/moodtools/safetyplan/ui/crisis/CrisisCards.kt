package com.moodtools.safetyplan.ui.crisis

import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CrisisLine
import com.moodtools.safetyplan.core.crisis.EmergencyNumber
import com.moodtools.safetyplan.core.crisis.LineKind
import com.moodtools.safetyplan.core.phone.PhoneIntents
import com.moodtools.safetyplan.ui.components.Card
import com.moodtools.safetyplan.ui.components.CardGroup
import com.moodtools.safetyplan.ui.components.inOnePiece
import com.moodtools.safetyplan.ui.components.leftToRight
import com.moodtools.safetyplan.ui.components.rememberCopier
import com.moodtools.safetyplan.ui.components.rememberOpener
import com.moodtools.safetyplan.ui.theme.LocalFillColors
import com.moodtools.safetyplan.ui.theme.isLargeText

/** What this device can do itself. Where it can't, a number is shown large with Copy, to use on another phone. */
class PhoneAbilities(val canCall: Boolean, val canText: Boolean)

private val BigShape = RoundedCornerShape(28.dp)

/** The first number as the large red button, the rest as smaller rows, each with the service it reaches. */
@Composable
fun EmergencyNumbers(numbers: List<EmergencyNumber>, country: String, words: CrisisWords, canCall: Boolean) {
    // One number can reach two services: one button, with both.
    val groups = numbers.groupBy { it.dial }.values.toList()
    val main = groups.firstOrNull()
    if (main == null) {
        Card { Text(stringResource(R.string.crisis_noEmergencyNumber, country), Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium) }
        return
    }
    MainEmergencyNumber(main.first(), words.services(main), canCall)
    if (groups.size > 1) CardGroup(groups.drop(1).map { group -> { SmallEmergencyNumber(group.first(), words.services(group), canCall) } })
}

@Composable
private fun MainEmergencyNumber(number: EmergencyNumber, service: String?, canCall: Boolean) {
    val open = rememberOpener()
    val intent = PhoneIntents.call(number.dial)
    val display = leftToRight(number.display)
    val colors = MaterialTheme.colorScheme
    val text: @Composable (Modifier, String) -> Unit = { modifier, title ->
        Column(modifier) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (service != null) Text(service, style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (canCall && intent != null) {
        Surface({ open(intent) }, Modifier.fillMaxWidth().semantics { role = Role.Button }, shape = BigShape, color = colors.error, contentColor = colors.onError) {
            val large = isLargeText()
            val icon: @Composable () -> Unit = { Icon(painterResource(R.drawable.ic_call), contentDescription = null, Modifier.size(if (large) 44.dp else 32.dp)) }
            val title = stringResource(R.string.crisis_call, display)
            if (large) {
                Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp)) { icon(); text(Modifier, title) }
            } else {
                Row(Modifier.heightIn(min = 104.dp).padding(horizontal = 20.dp, vertical = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { icon(); text(Modifier.weight(1f), title) }
            }
        }
    } else {
        Surface(Modifier.fillMaxWidth(), BigShape, colors.error, colors.onError) {
            Column(Modifier.padding(20.dp), Arrangement.spacedBy(14.dp)) {
                text(Modifier, display)
                CopyNumber(number.display, isOnColor = true)
            }
        }
    }
}

@Composable
private fun SmallEmergencyNumber(number: EmergencyNumber, service: String?, canCall: Boolean) {
    val open = rememberOpener()
    val copy = rememberCopier()
    val intent = PhoneIntents.call(number.dial).takeIf { canCall }
    val display = leftToRight(number.display)
    val copyLabel = stringResource(R.string.crisis_copyNumberLabel, display)
    Surface(
        { if (intent != null) open(intent) else copy(number.display) },
        Modifier.fillMaxWidth().semantics {
            role = Role.Button
            if (intent == null) onClick(copyLabel, null)
        },
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            if (intent != null) Icon(painterResource(R.drawable.ic_call), contentDescription = null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(if (intent != null) stringResource(R.string.crisis_call, display) else display, style = MaterialTheme.typography.titleMedium)
                if (service != null) Text(service, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            if (intent == null) Text(stringResource(R.string.common_copy), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The helpline for everyone, on its own blue card, with every way to reach it: "Call 988", "Text 988". */
@Composable
fun MainLineCard(ways: List<CrisisLine>, words: CrisisWords, phone: PhoneAbilities) {
    val line = ways.first()
    val fill = LocalFillColors.current
    Surface(Modifier.fillMaxWidth(), BigShape, fill.fill, fill.onFill) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 20.dp)) {
            LineWords(line, words, MaterialTheme.typography.titleMedium.copy(fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold), isOnColor = true)
            // Only a short label has room for the largest size.
            val isShort = line.kind == LineKind.CALL && line.display.orEmpty().length <= 14
            LineAction(line, words, phone, MaterialTheme.typography.labelLarge.copy(fontSize = if (isShort) 23.sp else 19.sp, lineHeight = 28.sp), isOnColor = true)
            for (way in ways.drop(1)) LineAction(way, words, phone, MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp, lineHeight = 24.sp), isOnColor = true)
        }
    }
}

/** A text line of another service, on a card of its own, with every way to reach it. */
@Composable
fun TextLineCard(ways: List<CrisisLine>, words: CrisisWords, phone: PhoneAbilities) {
    Card {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp)) {
            LineWords(ways.first(), words, MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold))
            for (way in ways) LineAction(way, words, phone, MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp, lineHeight = 24.sp))
        }
    }
}

/** Any other line, always with who it is for. */
@Composable
fun OtherLine(line: CrisisLine, words: CrisisWords, phone: PhoneAbilities) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 18.dp)) {
        LineWords(line, words, MaterialTheme.typography.titleMedium)
        LineAction(line, words, phone, MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun LineWords(line: CrisisLine, words: CrisisWords, nameStyle: TextStyle, isOnColor: Boolean = false) {
    Text(inOnePiece(line.name), Modifier.semantics { heading() }, style = nameStyle)
    words.audience(line)?.let { Text(it, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)) }
    val details = words.details(line)
    if (details.isNotEmpty()) Text(details, Modifier.padding(top = 3.dp), color = if (isOnColor) LocalContentColor.current else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

/** The line's button, or its number to copy where this device can't open it. */
@Composable
private fun LineAction(line: CrisisLine, words: CrisisWords, phone: PhoneAbilities, style: TextStyle, isOnColor: Boolean = false) {
    val open = rememberOpener()
    val intent = when (line.kind) {
        LineKind.CALL -> PhoneIntents.call(line.dial).takeIf { phone.canCall }
        LineKind.TEXT -> PhoneIntents.text(line.dial, line.keyword).takeIf { phone.canText }
        LineKind.WHATSAPP, LineKind.WEB -> line.link?.let { Intent(Intent.ACTION_VIEW, Uri.parse(it)) }
    }
    if (intent != null) {
        val icon = when (line.kind) {
            LineKind.CALL -> R.drawable.ic_call
            LineKind.TEXT, LineKind.WHATSAPP -> R.drawable.ic_text
            LineKind.WEB -> R.drawable.ic_globe
        }
        CardButton(words.action(line), icon, style, isOnColor, Modifier.padding(top = 14.dp)) { open(intent) }
        return
    }
    val number = line.display ?: return
    val shown = if (line.kind == LineKind.TEXT) words.action(line) else leftToRight(number)
    val problem = when {
        line.isDialedByHand -> R.string.crisis_dialByHand
        line.kind == LineKind.TEXT -> R.string.crisis_cantText
        else -> null // The top of the screen says it can't call.
    }
    Text(shown, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.headlineMedium)
    if (problem != null) Text(stringResource(problem), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
    CopyNumber(number, isOnColor, Modifier.padding(top = 14.dp))
}

@Composable
private fun CopyNumber(number: String, isOnColor: Boolean, modifier: Modifier = Modifier) {
    val copy = rememberCopier()
    val label = stringResource(R.string.crisis_copyNumberLabel, leftToRight(number))
    CardButton(stringResource(R.string.crisis_copyNumber), null, MaterialTheme.typography.labelLarge, isOnColor, modifier.semantics { contentDescription = label }) { copy(number) }
}

/** Pale blue on a white card, white on a coloured one. */
@Composable
private fun CardButton(text: String, @DrawableRes icon: Int?, style: TextStyle, isOnColor: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val container = if (isOnColor) Color.White else colors.secondaryContainer
    val content = if (isOnColor) Color(0xFF0F3C70) else colors.onSecondaryContainer
    val isBig = style.fontSize > 20.sp
    Button(
        onClick, modifier.fillMaxWidth().heightIn(min = if (isBig) 62.dp else 54.dp), shape = CircleShape,
        colors = ButtonDefaults.buttonColors(container, content), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(if (isLargeText()) 32.dp else 24.dp))
            Spacer(Modifier.width(9.dp))
        }
        Text(text, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, style = style)
    }
}
