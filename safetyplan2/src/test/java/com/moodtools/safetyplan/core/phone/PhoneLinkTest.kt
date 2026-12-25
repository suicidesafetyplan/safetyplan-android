package com.moodtools.safetyplan.core.phone

import com.moodtools.safetyplan.core.Fixtures
import com.moodtools.safetyplan.core.text
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLinkTest {
    @Test fun `every number in the shared list`() {
        val cases = Fixtures.json("phone-numbers.json") as JsonArray
        assertTrue(cases.size >= 61)
        val wrong = cases.mapNotNull { case ->
            val dial = PhoneLink.dialable(case.text("input"))
            if (dial == case.text("dial")) null else "${case.text("input")} -> $dial, not ${case.text("dial")} (${case.text("note")})"
        }
        assertEquals(emptyList<String>(), wrong)
    }

    @Test fun `no number`() = assertEquals(null, PhoneLink.dialable(null))

    @Test fun `digits beyond the basic plane`() = assertEquals("911", PhoneLink.dialable("\uD835\uDFD7\uD835\uDFCF\uD835\uDFCF")) // Mathematical bold 911.

    @Test fun `the same number however it is written`() {
        assertTrue(PhoneLink.isSame("555 010 0123", "(555) 010-0123"))
        assertTrue(PhoneLink.isSame("555 0100 x1", "555-0100 x1"))
        assertFalse(PhoneLink.isSame("555 0100 x1", "555 0100 x2"))
        assertFalse(PhoneLink.isSame("ask Jo", "ask Jo"))
    }
}
