package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Found in a read of YtVpnService.onStartCommand: a start with no usable browser disarmed the watchdog at once for every origin except the watchdog and boot.
   An Always-on (system) start after a reboot or sticky restart is such an origin, yet Chrome mid-update can look missing for a moment (StartGate.BROWSER_MISSING_MAX).
   The disarm came before failStart, so the retry added for system starts (retryDelayMs) saw armed = false and never ran: the filter stayed off, and without lockdown nothing told the user.
   A system start now counts misses like a boot start. Not compiled, not run. */
class SystemNoBrowserTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }

    @Test fun theFirstMissOnASystemStartDoesNotDisarm() {
        assertFalse(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 1, fromBoot = false, systemStart = true))
    }
    @Test fun theSecondMissInARowDisarmsLikeForBootAndWatchdog() {
        assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = StartGate.BROWSER_MISSING_MAX, fromBoot = false, systemStart = true))
    }
    @Test fun aUserStartStillDisarmsAtOnce() {
        assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 0, fromBoot = false, systemStart = false))
        assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 1, fromBoot = false))
    }
    @Test fun aSystemStartThatFindsNoBrowserIsRetriedAfterAtLeastAMinute() {
        val d = StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false, noBrowser = true, stopRequested = false, systemStart = true)
        assertNotNull(d); assertTrue("$d", d!! >= 60_000L)
    }
    @Test fun theServiceCountsAndPassesTheSystemOrigin() {
        assertTrue(flat.contains("valnoBrowserN=if(fromWatchdog||fromBoot||startedBySystem)Watchdog.bumpNoBrowser(this)else0"))
        assertTrue(flat.contains("StartGate.disarmsOnMissingBrowser(fromWatchdog,noBrowserN,fromBoot,startedBySystem)"))
    }
}
