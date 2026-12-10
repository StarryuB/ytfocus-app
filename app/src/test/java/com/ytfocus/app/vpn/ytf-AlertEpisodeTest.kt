package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* Critique 6 (a) and (b): one alert per down episode, and only the watchdog's own alert is removed after a start. */
class AlertEpisodeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun fail(): () -> Unit = { throw IllegalStateException("refused") }

    @Test fun fiveRefusedRestartsShowTheAlertOnce() {
        val flag = MemoryFlag(); var shown = 0
        repeat(5) { WatchdogRestart.attempt(fail(), { shown++ }, flag) }
        assertEquals("a swiped alert must not come back at every retry", 1, shown)
    }

    @Test fun nextEpisodeAlertsAgain() {
        val flag = MemoryFlag(); var shown = 0
        repeat(3) { WatchdogRestart.attempt(fail(), { shown++ }, flag) }
        flag.shown = false                       /* the service ran again: resetDown */
        repeat(3) { WatchdogRestart.attempt(fail(), { shown++ }, flag) }
        assertEquals(2, shown)
    }

    @Test fun anAlertThatFailedToShowIsTriedAgain() {
        val flag = MemoryFlag(); var tries = 0
        repeat(2) { WatchdogRestart.attempt(fail(), { tries++; if (tries == 1) throw SecurityException("no permission") }, flag) }
        assertEquals(2, tries)
        assertTrue(flag.shown)
    }

    @Test fun successfulRestartNeverAlerts() {
        val flag = MemoryFlag(); var shown = 0
        assertTrue(WatchdogRestart.attempt({}, { shown++ }, flag)); assertEquals(0, shown)
    }

    @Test fun onlyTheWatchdogsOwnAlertIsRemovedAfterAStart() {
        val none = MemoryFlag()
        assertFalse("an alert the service posted (stopped unexpectedly) must stay", WatchdogRestart.takeShown(none))
        val shown = MemoryFlag().also { it.shown = true }
        assertTrue(WatchdogRestart.takeShown(shown))
        assertFalse("the flag is spent", shown.shown)
        assertFalse(WatchdogRestart.takeShown(shown))
    }
}
