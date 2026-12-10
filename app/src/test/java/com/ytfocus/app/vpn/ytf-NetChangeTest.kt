package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class NetChangeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() }
    }

    /** Wi-Fi to 4G: UDP flows, TCP flows and live proxy sessions hold sockets of the old network */
    @Test fun aSwitchResetsEverythingThatHoldsOldSockets() {
        val p = NetChange.plan(prev = 1L, now = 2L)
        assertTrue(p.dropOrigins && p.resetDns); assertTrue("udp", p.closeUdp); assertTrue("tcp", p.resetTcp); assertTrue("proxy live", p.resetProxyLive)
    }
    @Test fun losingTheNetworkResetsToo() {
        val p = NetChange.plan(prev = 1L, now = null)
        assertTrue(p.closeUdp && p.resetTcp && p.resetProxyLive)
    }
    /** the first report (registration) and a repeat of the same network have nothing stale */
    @Test fun firstReportAndSameNetworkOnlyDropPoolsAndDns() {
        for (p in listOf(NetChange.plan(null, 1L), NetChange.plan(1L, 1L))) {
            assertTrue(p.dropOrigins && p.resetDns); assertFalse(p.closeUdp || p.resetTcp || p.resetProxyLive)
        }
    }
    @Test fun lateLostOfTheOldNetworkIsIgnored() {
        assertTrue(NetChange.isStaleLost(lost = 1L, current = 2L))
        assertFalse(NetChange.isStaleLost(lost = 2L, current = 2L))
        assertFalse(NetChange.isStaleLost(lost = 1L, current = null))
    }
    @Test fun serviceAppliesThePlan() {
        assertTrue(flat.contains("NetChange.plan("))
        assertTrue(flat.contains("NetChange.isStaleLost("))
        assertTrue(flat.contains("udpNat?.closeAll()"))
        assertTrue(flat.contains("resetFlows()"))
        assertTrue(flat.contains("resetLive()"))
    }
}
