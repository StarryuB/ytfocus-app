package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class WatchdogRestartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun refusedRestartRaisesTheAlert() {
        var alerts = 0
        val ok = WatchdogRestart.attempt({ throw IllegalStateException("not allowed") }, { alerts++ })
        assertFalse(ok); assertEquals("the filter stays off: tell the user", 1, alerts)
    }
    @Test fun successfulRestartRaisesNoAlert() {
        var alerts = 0
        assertTrue(WatchdogRestart.attempt({}, { alerts++ })); assertEquals(0, alerts)
    }
    @Test fun aFailingAlertDoesNotEscapeTheReceiver() {
        val ok = WatchdogRestart.attempt({ throw SecurityException("x") }, { throw RuntimeException("no notification permission") })
        assertFalse(ok)
    }
}
