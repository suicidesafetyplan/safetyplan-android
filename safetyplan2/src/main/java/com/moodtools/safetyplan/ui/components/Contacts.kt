package com.moodtools.safetyplan.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.phone.PhoneIntents
import com.moodtools.safetyplan.core.plan.PlanItem
import com.moodtools.safetyplan.ui.theme.OwnText
import com.moodtools.safetyplan.ui.theme.isLargeText

/** What a contact is called: the name, or the number when there is none. */
val PlanItem.contactName: String get() = text.ifBlank { phone.orEmpty() }

/** Keeps a phone number left to right inside right-to-left text. */
fun leftToRight(number: String): String = "\u2066$number\u2069"

/** Keeps a name in its own direction: "988 Suicide & Crisis Lifeline" would end in 988 inside right-to-left text. */
fun inOnePiece(name: String): String = "\u2068$name\u2069"

/** One person with round Call and Text buttons: the same on Plan and Crisis. [actions] comes from [rememberContactActions]. */
@Composable
fun ContactRow(contact: PlanItem, actions: ContactActions, modifier: Modifier = Modifier) {
    val phone = contact.phone
    val words: @Composable (Modifier) -> Unit = {
        Column(it.semantics(mergeDescendants = true) {}) {
            Text(if (contact.text.isBlank()) leftToRight(contact.contactName) else contact.text, style = OwnText.name)
            if (contact.text.isNotBlank() && phone != null) {
                Text(leftToRight(phone), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    val buttons: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(if (isLargeText()) 14.dp else 8.dp)) {
            RoundButton(R.drawable.ic_call, stringResource(R.string.contact_call, contact.contactName), { actions.open(contact, false) })
            RoundButton(R.drawable.ic_text, stringResource(R.string.contact_text, contact.contactName), { actions.open(contact, true) })
        }
    }
    if (isLargeText()) {
        Column(modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
            words(Modifier.fillMaxWidth())
            if (phone != null) buttons()
        }
    } else {
        Row(modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 5.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            if (phone != null) buttons()
        }
    }
}

/** Opens the phone's dialer or messages app with a contact's number. The person presses Call or Send there. */
fun interface ContactActions {
    fun open(contact: PlanItem, isText: Boolean)
}

/**
 * What a [ContactRow]'s buttons do. There is no question of our own: the dialer and the messages app already wait
 * for a second press, and in a crisis one tap less matters. Only on a device that can't call or text, or with a
 * number that can't be dialed, a message shows the number to copy, over the screen that calls this.
 */
@Composable
fun rememberContactActions(): ContactActions {
    val context = LocalContext.current
    val open = rememberOpener()
    val copy = rememberCopier()
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var phone by rememberSaveable { mutableStateOf("") }
    var problem by rememberSaveable { mutableIntStateOf(R.string.contact_badNumber) }

    name?.let { shown ->
        val close = { name = null }
        val text = if (shown == phone) stringResource(problem) else leftToRight(phone) + "\n\n" + stringResource(problem)
        val title = if (shown == phone) leftToRight(shown) else shown
        Dialog(title, text, stringResource(R.string.crisis_copyNumber), { copy(phone); close() }, close, stringResource(R.string.common_cancel))
    }
    return ContactActions { contact, isText ->
        val intent = if (isText) PhoneIntents.text(contact.phone) else PhoneIntents.call(contact.phone)
        val reason = when {
            intent == null -> R.string.contact_badNumber
            isText && !PhoneIntents.canText(context) -> R.string.crisis_cantText
            !isText && !PhoneIntents.canCall(context) -> R.string.crisis_cantCall
            else -> null
        }
        if (reason == null) {
            intent?.let(open)
        } else {
            phone = contact.phone.orEmpty()
            problem = reason
            name = contact.contactName
        }
    }
}
