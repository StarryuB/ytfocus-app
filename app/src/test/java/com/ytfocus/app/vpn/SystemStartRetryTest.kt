package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* lane/system-start-retry. An Always-on (system) start that fails while the watchdog flag is armed had no retry and no alert:
   Critic15 #8 assumed "a tick is pending", but the flag is a prefs boolean and the alarm lives in AlarmManager, which clears it on an app force-stop.
   So the system start is retried like a boot start (the alert pin stays: no "leave lockdown" alert at once). */
class SystemStartRetryTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }

    @Test fun aFailedSystemStartWhileArmedIsRetriedLikeABootStart() {
        assertEquals(BOOT_RESTART_MS, StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, noBrowser = false, stopRequested = false, systemStart = true))
    }
    @Test fun theNoBrowserWaitIsAtLeastAMinuteForASystemStartToo() {
        val d = StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, noBrowser = true, stopRequested = false, systemStart = true)
        assertNotNull(d); assertTrue("$d", d!! >= 60_000L)
    }
    @Test fun noRetryWhenDisarmedStoppedOrWatchdogOwnedAndUserStartsAreStillNotRetried() {
        assertNull(StartFailPolicy.retryDelayMs(armed = false, fromWatchdog = false, fromBoot = false, systemStart = true))
        assertNull(StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, stopRequested = true, systemStart = true))
        assertNull("the alarm receiver already scheduled the next tick", StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = true, fromBoot = false, systemStart = true))
        assertNull("a user start is not retried", StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, systemStart = false))
    }
    @Test fun theNoAlertPinOfCritic15StaysAndEveryArmedSystemStartFailureHasARetry() {
        assertFalse(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true, fromBoot = false, systemStart = true))
        assertNotNull(StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, systemStart = true))
    }
    @Test fun failStartPassesWhetherTheSystemStartedIt() {
        assertTrue(flat.contains("StartFailPolicy.retryDelayMs(Watchdog.isArmed(this),fromWatchdog,fromBoot,noBrowser,stopRequested,startedBySystem)"))
    }
}
