package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkV4Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc by lazy { File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "") }

    // (1) 464XLAT: IPv6-only network with a stacked clat IPv4 link
    @Test fun v6OnlyWithStackedClatV4HasV4() = assertTrue(VpnPlan.hasV4(listOf("2001:db8::1234", "fe80::1", "192.0.0.4"), listOf(false, true)))
    @Test fun v6OnlyWithoutStackedLinkHasNoV4() = assertFalse(VpnPlan.hasV4(listOf("2001:db8::1234", "fe80::1"), listOf(false)))
    @Test fun gatewaylessV4DefaultRouteCounts() = assertTrue(VpnPlan.hasV4(listOf("10.1.2.3"), listOf(true)))
    @Test fun v4AddressWithOnlyAV6DefaultRouteHasNoV4() = assertFalse(VpnPlan.hasV4(listOf("10.1.2.3", "2001:db8::2"), listOf(false)))
    @Test fun linkLocalV4DoesNotCount() = assertFalse(VpnPlan.hasV4(listOf("169.254.3.4"), listOf(true)))
    @Test fun readsTheStackedLinksAndTheRouteFamily() {
        assertTrue(svc.contains("allLinkAddressesOf(lp)"))
        assertTrue(svc.contains("allRoutesOf(lp)"))
        assertEquals("lp.linkAddresses only as the Throwable fallback", 1, svc.split("lp.linkAddresses").size - 1)
        assertTrue(svc.contains("catch(_:Throwable){lp.linkAddresses}"))
        assertFalse(svc.contains("it.gatewayisjava.net.Inet4Address"))
        assertTrue(svc.contains("it.destination.addressisjava.net.Inet4Address"))
    }

    // (2) link change decision
    @Test fun armedAndIpv4ChangedTearsDown() = assertTrue(RebuildGate.shouldTearDownOnLinkChange(true, false, true, false))
    @Test fun armedAndIpv4LostTearsDown() = assertTrue(RebuildGate.shouldTearDownOnLinkChange(true, true, false, false))
    @Test fun notArmedNeverTearsDown() = assertFalse(RebuildGate.shouldTearDownOnLinkChange(false, false, true, false))
    @Test fun stopUnderWayNeverTearsDown() = assertFalse(RebuildGate.shouldTearDownOnLinkChange(true, false, true, true))
    @Test fun sameStateNeverTearsDown() = assertFalse(RebuildGate.shouldTearDownOnLinkChange(true, true, true, false))
    @Test fun serviceDecidesWithTheGateAndRereadsAfterTheDebounce() {
        assertTrue(svc.split("RebuildGate.shouldTearDownOnLinkChange(").size - 1 >= 2)
        assertTrue(svc.contains("valnowV4=underlyingHasV4()"))
        assertTrue(svc.contains("Watchdog.schedule(this,RebuildGate.RESTART_MS)"))
    }
    @Test fun firstStateIsCheckedRightAfterEstablish() =
        assertTrue(svc.contains("tunRunning=truelatestLinkV4=underlyingHasV4()checkRebuild()"))
}
