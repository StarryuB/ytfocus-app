package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class Critic8Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(n: String) = listOf(File("src/main/java/com/ytfocus/app/vpn/$n"), File("app/src/main/java/com/ytfocus/app/vpn/$n")).first { it.isFile }.readText()

    @Test fun startWhileTunnelUpDoesNothing() {
        assertEquals(StartGate.Step.NOTHING, StartGate.step(vpnUp = true))
        assertEquals(StartGate.Step.OPEN, StartGate.step(vpnUp = false))
    }

    /** the service must pass the real state, not a literal, and must not rearm before the early return */
    @Test fun serviceUsesTheRealTunnelState() {
        val s = src("YtVpnService.kt")
        assertFalse("literal vpnUp = false", s.contains("rearmsTearDown(vpnUp = false)"))
        val step = s.indexOf("StartGate.step(vpnInterface != null)")
        val rearm = s.indexOf("tearDownGate.rearm()")
        assertTrue("step call missing", step >= 0)
        assertTrue("rearm must come after the step decision", rearm > step)
    }

    @Test fun tickSeeingServiceRunningClearsTheWatchdogAlert() {
        val f = MemoryFlag(); f.shown = true
        var cleared = 0
        WatchdogRestart.onTickRunning(f) { cleared++ }
        assertEquals(1, cleared); assertFalse(f.shown)
    }

    @Test fun tickWithNoAlertClearsNothing() {
        val f = MemoryFlag(); var cleared = 0
        WatchdogRestart.onTickRunning(f) { cleared++ }
        assertEquals(0, cleared)
    }

    /** resetDown only resets the back-off counter: the alert flag is spent by takeShown, never lost while the alert is still up */
    @Test fun resetDownKeepsTheAlertFlag() {
        val line = src("Watchdog.kt").lines().first { it.contains("fun resetDown") }
        assertFalse(line, line.contains("ALERTED"))
    }

    @Test fun receiverRunningBranchUsesOnTickRunning() {
        val line = src("Watchdog.kt").lines().first { it.contains("YtVpnService.isRunning.value) {") }
        assertTrue(line, line.contains("onTickRunning"))
    }
}
