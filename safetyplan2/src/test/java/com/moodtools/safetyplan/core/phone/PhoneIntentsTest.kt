package com.moodtools.safetyplan.core.phone

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneIntentsTest {
    @Test fun `a call opens the dialer with the cleaned number`() {
        val intent = PhoneIntents.call("+44 (0)20 7946 0000 ext 4")!!
        assertEquals(Intent.ACTION_DIAL, intent.action)
        assertEquals("tel:+442079460000", intent.dataString)
    }

    @Test fun `a text`() {
        val intent = PhoneIntents.text("(555) 010-0123")!!
        assertEquals(Intent.ACTION_SENDTO, intent.action)
        assertEquals("smsto:5550100123", intent.dataString)
        assertNull(intent.getStringExtra("sms_body"))
    }

    @Test fun `a text line's keyword is written in the message`() {
        val intent = PhoneIntents.text("741741", "HOME")!!
        assertEquals("smsto:741741?body=HOME", intent.dataString)
        assertEquals("HOME", intent.getStringExtra("sms_body"))
        assertEquals("smsto:+123?body=A%20%26%20B", PhoneIntents.text("+123", "A & B")!!.dataString)
    }

    @Test fun `nothing to dial, nothing to open`() {
        assertNull(PhoneIntents.call("*67 555 0100"))
        assertNull(PhoneIntents.text("call me"))
        assertNull(PhoneIntents.call(null))
    }
}
