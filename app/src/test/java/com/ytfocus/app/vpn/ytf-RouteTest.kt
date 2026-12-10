package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* The proxy resolves the SNI name itself. For hosts we do not decrypt, the browser's own destination IP must be used. */
class RouteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun decryptedHostGoesThroughTheProxy() { assertEquals(FlowRoute.PROXY, FlowRoute.of("www.youtube.com", mitm = true)) }
    @Test fun blindHostWithSniGoesDirectToTheBrowsersIp() { assertEquals(FlowRoute.DIRECT, FlowRoute.of("rr1.googlevideo.com", mitm = false)) }
    @Test fun noSniGoesDirect() { assertEquals(FlowRoute.DIRECT, FlowRoute.of(null, mitm = false)) }
    @Test fun noSniEvenIfMitmFlagIsSetGoesDirect() { assertEquals(FlowRoute.DIRECT, FlowRoute.of(null, mitm = true)) }
}
