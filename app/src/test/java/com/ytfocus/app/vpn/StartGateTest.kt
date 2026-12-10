package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class StartGateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun noSupportedBrowserMeansTheVpnDoesNotStart() { assertFalse(StartGate.mayEstablish(false)) }
    @Test fun aSupportedBrowserStarts() { assertTrue(StartGate.mayEstablish(true)) }
}
