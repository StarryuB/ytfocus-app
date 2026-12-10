package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class BootPlanTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun filterWasOffNothingIsScheduled() { assertNull("a filter the user stopped must not come back after a reboot", bootRestartDelayMs(armed = false)) }
    @Test fun filterWasOnRestartsSoon() { assertEquals(20_000L, bootRestartDelayMs(armed = true)) }
    @Test fun restartIsBeforeTheFirstBackoffStep() { assertTrue(BOOT_RESTART_MS < Watchdog.INTERVAL_MS) }
}
