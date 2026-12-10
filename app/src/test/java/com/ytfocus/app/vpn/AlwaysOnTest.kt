package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlwaysOnTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun enabledOnlyForExactPackage() {
        assertTrue(AlwaysOn.isEnabled("com.ytfocus.app", "com.ytfocus.app"))
        assertFalse(AlwaysOn.isEnabled("com.other.vpn", "com.ytfocus.app"))
        assertFalse(AlwaysOn.isEnabled(null, "com.ytfocus.app"))
        assertFalse(AlwaysOn.isEnabled("", "com.ytfocus.app"))
    }

    @Test fun lockdownParsesFlag() {
        assertTrue(AlwaysOn.isLockdown("1"))
        assertFalse(AlwaysOn.isLockdown("0"))
        assertFalse(AlwaysOn.isLockdown(null))
    }

    /* AOSP Vpn.startAlwaysOnVpn starts the service with startService(Intent(VpnConfig.SERVICE_INTERFACE)), a non-null intent whose action is "android.net.VpnService"; the dev guide says to disable UI that disconnects an always-on VPN because the system and Settings control it. */
    @Test fun alwaysOnStopHandsOverToVpnSettings() {
        assertEquals(AlwaysOn.StopAction.STOP, AlwaysOn.stopAction(AlwaysOn.Status(enabled = false, lockdown = false)))
        assertEquals(AlwaysOn.StopAction.OPEN_VPN_SETTINGS, AlwaysOn.stopAction(AlwaysOn.Status(enabled = true, lockdown = false)))
        assertEquals(AlwaysOn.StopAction.OPEN_VPN_SETTINGS, AlwaysOn.stopAction(AlwaysOn.Status(enabled = true, lockdown = true)))
    }
    @Test fun alwaysOnStopLabelExistsInBothLanguages() {
        for (d in listOf("values", "values-vi"))
            assertTrue(d, java.io.File("src/main/res/$d/strings.xml").readText().contains("name=\"stop_in_vpn_settings\""))
    }
    @Test fun systemStartIsTheServiceInterfaceActionToo() {
        assertTrue(StartPolicy.isSystemStart("android.net.VpnService"))
        assertTrue(StartPolicy.isSystemStart(null))
        assertEquals(StartPolicy.Kind.START, StartPolicy.kind("android.net.VpnService"))
    }

    /* VpnService.isAlwaysOn()/isLockdownEnabled() are instance methods ("whether the service is running in always-on mode"): no app-side API, so the recorded flag is trusted while the service runs and expires after 24 h without a start. */
    private val h = 3_600_000L
    @Test fun recordedFlagTrustedWhileRunning() {
        assertTrue(AlwaysOn.isFresh(recordedAt = 0, now = 100 * h, running = true))
    }
    @Test fun recordedFlagExpiresWhenNotRunningAfterADay() {
        assertTrue(AlwaysOn.isFresh(recordedAt = 0, now = 23 * h, running = false))
        assertFalse(AlwaysOn.isFresh(recordedAt = 0, now = 25 * h, running = false))
    }
    @Test fun neverRecordedIsNotFresh() { assertFalse(AlwaysOn.isFresh(recordedAt = 0L, now = 1 * h, running = true, recorded = false)) }
    @Test fun staleStatusReadsAsOff() {
        assertEquals(AlwaysOn.Status(false, true), AlwaysOn.applyFreshness(AlwaysOn.Status(true, true), fresh = false))
        assertEquals(AlwaysOn.Status(true, true), AlwaysOn.applyFreshness(AlwaysOn.Status(true, true), fresh = true))
    }
}
