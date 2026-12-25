package com.moodtools.safetyplan.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.moodtools.safetyplan.BuildConfig
import com.moodtools.safetyplan.R
import com.moodtools.safetyplan.core.crisis.CrisisResolver
import com.moodtools.safetyplan.graph
import java.util.Locale

/** "Tell us": an email to the makers with the app's version and the country filled in, and never anything from the plan. */
object Feedback {
    const val ADDRESS = "support@inquiryhealth.com"

    fun intent(context: Context, country: String?): Intent {
        val body = context.getString(
            R.string.feedback_body, BuildConfig.VERSION_NAME, "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}", country ?: "-",
        )
        val uri = "mailto:$ADDRESS?subject=${Uri.encode(context.getString(R.string.feedback_subject))}&body=${Uri.encode(body)}"
        return Intent(Intent.ACTION_SENDTO, Uri.parse(uri))
    }
}

/** A country's name in the language of the app. */
fun countryName(region: String, locale: Locale): String = Locale.Builder().setRegion(region).build().getDisplayCountry(locale).ifBlank { region }

/** Opens the email, or shows the address to copy when there is no email app. */
@Composable
fun rememberFeedback(): () -> Unit {
    val context = LocalContext.current
    var noMail by rememberSaveable { mutableStateOf(false) }
    val copy = rememberCopier()
    if (noMail) {
        Dialog(
            stringResource(R.string.feedback_action), stringResource(R.string.feedback_noMail, Feedback.ADDRESS), stringResource(R.string.feedback_copyEmail),
            { copy(Feedback.ADDRESS); noMail = false }, { noMail = false }, stringResource(R.string.common_cancel),
        )
    }
    return {
        val graph = context.graph
        val region = CrisisResolver.resolve(graph.crisis.data.value, graph.settings.settings.value.country, graph.countrySources).region
        val country = region?.let { countryName(it, Locale.ENGLISH) }
        if (!context.open(Feedback.intent(context, country))) noMail = true
    }
}
