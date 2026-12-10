package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class StartFailPolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/" + p) }.first { it.exists() }.readText().replace(Regex("\\s+"), "")
    @Test fun userStartUnderLockdownAlerts() = assertTrue(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true))
    @Test fun userStartWithoutLockdownDoesNot() = assertFalse(StartFailPolicy.lockdownAlert(lockdown = false, fromWatchdog = false, armed = false))
    @Test fun watchdogStartStillRetryingLeavesItToTheWatchdogCounter() = assertFalse(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = true, armed = true))
    @Test fun watchdogStartThatDisarmedItselfAlerts() = assertTrue(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = true, armed = false))
    @Test fun everyFailurePathCallsItAfterTheDisarm() {
        val s = flat("YtVpnService.kt")
        /* one helper does the alert for every failed start (failStart); the disarms stay in front of it */
        assertEquals("failStart: the stale branch and the normal one", 2, s.split("lockdownStartAlert(fromWatchdog,fromBoot)").size - 1)
        assertTrue(s.contains("if(StartGate.disarmsOnMissingBrowser(fromWatchdog,noBrowserN,fromBoot,startedBySystem))Watchdog.disarm(this)failStart(fromWatchdog,fromBoot,noBrowser=true)"))
        assertTrue(s.contains("if(d.disarm)Watchdog.disarm(this)"))
        /* a user Start that fails reports every time (force) and still marks the episode, so the next watchdog tick does not post it again */
        assertTrue(s.contains("WatchdogRestart.lockdownStuck({StopAlert.showLockdownStuck(this)},Watchdog.lockdownFlag(this),force=true)"))
    }
}
