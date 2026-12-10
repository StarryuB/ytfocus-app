package com.ytfocus.app.ui

import com.ytfocus.app.R
import com.ytfocus.app.vpn.PrivateDnsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Home shows the Private DNS note only in the hostname (strict) mode. */
class PrivateDnsNoteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun strictShowsTheNote() = assertEquals(R.string.home_private_dns_strict, privateDnsNote(PrivateDnsMode.STRICT))
    @Test fun automaticAndOffShowNothing() {
        assertNull(privateDnsNote(PrivateDnsMode.OPPORTUNISTIC))
        assertNull(privateDnsNote(PrivateDnsMode.OFF))
    }
}
