package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* onStartCommand(null, ...) is how the system starts the service for Always-on VPN and after a restart
   of a START_STICKY service. No screen is in front of the user then, so a start that cannot finish for a
   reason only the user can fix (the CA cannot be read) must raise a notification, not only Home's error line. */
class StartPolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun nullIntentIsASystemStart() { assertTrue(StartPolicy.isSystemStart(null)) }
    @Test fun explicitActionIsNotASystemStart() {
        assertFalse(StartPolicy.isSystemStart(YtVpnService.ACTION_STOP))
        assertFalse(StartPolicy.isSystemStart(YtVpnService.ACTION_REFRESH_NOTIF))
    }
    @Test fun systemStartThatFailsOnCaAlerts() { assertTrue(StartPolicy.alertOnCaFailure(systemStart = true)) }
    @Test fun userPressedStartSeesHomeInstead() { assertFalse(StartPolicy.alertOnCaFailure(systemStart = false)) }
    /* a null intent still runs the normal start: it must not be read as Stop or Refresh */
    @Test fun nullIntentIsNeitherStopNorRefresh() {
        assertEquals(StartPolicy.Kind.START, StartPolicy.kind(null))
        assertEquals(StartPolicy.Kind.STOP, StartPolicy.kind(YtVpnService.ACTION_STOP))
        assertEquals(StartPolicy.Kind.REFRESH, StartPolicy.kind(YtVpnService.ACTION_REFRESH_NOTIF))
    }
}
