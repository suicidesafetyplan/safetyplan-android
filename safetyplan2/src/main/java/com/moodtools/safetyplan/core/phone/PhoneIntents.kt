package com.moodtools.safetyplan.core.phone

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri

/**
 * Opens the phone's own apps with a number filled in. The person always presses Call or Send there: the app
 * never calls or sends anything itself, and needs no permission.
 */
object PhoneIntents {
    /** The dialer with [phone] (as typed, or a hotline's `dial`) filled in. Null when it can't be dialed. */
    fun call(phone: String?): Intent? =
        PhoneLink.dialable(phone)?.let { Intent(Intent.ACTION_DIAL, Uri.parse("tel:$it")) }

    /** A new message to [phone], with [keyword] already written when a text line asks for one. */
    fun text(phone: String?, keyword: String? = null): Intent? {
        val dial = PhoneLink.dialable(phone) ?: return null
        val word = keyword?.takeIf { it.isNotBlank() }
        val uri = Uri.parse("smsto:" + Uri.encode(dial, "+") + if (word == null) "" else "?body=" + Uri.encode(word))
        // Messages apps read the words from one or the other.
        return Intent(Intent.ACTION_SENDTO, uri).apply { if (word != null) putExtra("sms_body", word) }
    }

    /** False on a tablet without a phone app: show the number and let it be copied. */
    fun canCall(context: Context): Boolean = hasPhone(context) && opens(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:")))

    fun canText(context: Context): Boolean = hasPhone(context) && opens(context, Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")))

    private fun hasPhone(context: Context): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

    private fun opens(context: Context, intent: Intent): Boolean = intent.resolveActivity(context.packageManager) != null
}
