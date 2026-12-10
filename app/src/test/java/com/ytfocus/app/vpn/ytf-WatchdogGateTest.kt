package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class WatchdogGateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun blockedStartForMissingBrowserDisarmsTheWatchdog() { assertTrue(StartGate.disarmsWatchdog(false)) }
    @Test fun normalStartKeepsTheWatchdog() { assertFalse(StartGate.disarmsWatchdog(true)) }
}
