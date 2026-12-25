package com.moodtools.safetyplan.ui.plan

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.ui.components.ChoiceDialog
import com.moodtools.safetyplan.ui.components.LocalNotices
import com.moodtools.safetyplan.ui.components.leftToRight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A person chosen from the phone's contacts, and every number the picker gave. */
data class ContactPick(val name: String, val phones: List<String>)

/**
 * The phone's own contact list, showing phone numbers. It runs in the contacts app and gives this app only what
 * was chosen, so no permission is needed. A person with several numbers is listed with each of them.
 */
internal class PickPhoneNumber : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent = Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == Activity.RESULT_OK) intent?.data else null
}

internal object ContactReader {
    /** Null when the choice can't be read. */
    suspend fun read(resolver: ContentResolver, uri: Uri): ContactPick? = withContext(Dispatchers.IO) {
        try {
            resolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { cursor ->
                val rows = buildList { while (cursor.moveToNext()) add(cursor.getString(0).orEmpty() to cursor.getString(1).orEmpty()) }
                val name = rows.firstOrNull()?.first ?: return@use null
                ContactPick(name, rows.filter { it.first == name }.map { it.second.trim() }.filter { it.isNotEmpty() }.distinct())
            }
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/** Opens the phone's contacts; [onPick] gets the name and number chosen. */
@Composable
fun rememberContactPicker(onPick: (name: String, phone: String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val notices = LocalNotices.current
    val noNumber = stringResource(R.string.contact_noNumber)
    val cantOpen = stringResource(R.string.problem_cantOpen)
    var askName by rememberSaveable { mutableStateOf("") }
    var askPhones by rememberSaveable { mutableStateOf(arrayListOf<String>()) }

    val launcher = rememberLauncherForActivityResult(PickPhoneNumber()) { uri ->
        if (uri != null) scope.launch {
            val pick = ContactReader.read(context.contentResolver, uri)
            when {
                pick == null -> notices.show(cantOpen)
                pick.phones.size > 1 -> {
                    askName = pick.name
                    askPhones = ArrayList(pick.phones)
                }
                else -> {
                    onPick(pick.name, pick.phones.firstOrNull())
                    if (pick.phones.isEmpty()) notices.show(noNumber)
                }
            }
        }
    }
    if (askPhones.isNotEmpty()) {
        val close = { askPhones = arrayListOf() }
        ChoiceDialog(
            stringResource(R.string.contact_chooseNumber, askName), null,
            askPhones.map { phone -> leftToRight(phone) to { close(); onPick(askName, phone) } }, stringResource(R.string.common_cancel), close,
        )
    }
    return {
        try {
            launcher.launch(Unit)
        } catch (_: ActivityNotFoundException) {
            notices.show(cantOpen)
        }
    }
}
