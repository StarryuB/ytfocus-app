package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivateDnsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun settingValuesMapToModes() {
        assertEquals(PrivateDnsMode.OFF, PrivateDns.parse("off"))
        assertEquals(PrivateDnsMode.STRICT, PrivateDns.parse("hostname"))
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse("opportunistic"))
    }

    @Test fun unsetOrUnknownIsAutomatic() {
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse(null))
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse(""))
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse("something-new"))
    }

    @Test fun valueIsTrimmedAndCaseInsensitive() {
        assertEquals(PrivateDnsMode.STRICT, PrivateDns.parse(" Hostname "))
    }
}
