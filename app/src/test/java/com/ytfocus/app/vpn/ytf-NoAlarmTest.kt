package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* Critique 7 #1: when no alarm can be set the watchdog is dead; that is an attempt that failed, so the user is told once. */
class NoAlarmTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun noAlarmRaisesTheAlertOnce() {
        val flag = MemoryFlag(); var shown = 0
        repeat(3) { WatchdogRestart.noAlarm({ shown++ }, flag) }
        assertEquals(1, shown)
    }
    @Test fun anAlarmThatWasSetRaisesNothing() {
        var shown = 0
        WatchdogRestart.noAlarm({ shown++ }, MemoryFlag(), kind = AlarmKind.INEXACT)
        WatchdogRestart.noAlarm({ shown++ }, MemoryFlag(), kind = AlarmKind.EXACT)
        assertEquals(0, shown)
    }
}
