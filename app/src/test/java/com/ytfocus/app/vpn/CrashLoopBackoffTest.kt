package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Written, NOT run (gradle paused). Pairs with tools/CrashLoopSim.java. */
class CrashLoopBackoffTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun watchdogStartDoesNotEndTheDownEpisode() = assertFalse(ArmPolicy.userStart(true, null, fromWatchdog = true))
    @Test fun stickyRestartDoesNotEndTheDownEpisode() = assertFalse(ArmPolicy.userStart(false, null, fromWatchdog = false))
    @Test fun alwaysOnStartDoesNotEndTheDownEpisode() = assertFalse(ArmPolicy.userStart(true, "android.net.VpnService", fromWatchdog = false))
    @Test fun theStartButtonEndsIt() = assertTrue(ArmPolicy.userStart(true, null, fromWatchdog = false))
    @Test fun repeatedCrashesBackOffToTenMinutes() {
        assertEquals(listOf(60_000L, 120_000L, 240_000L, 480_000L, 600_000L), (1..5).map { WatchdogBackoff.delayMs(it) })
    }
}
