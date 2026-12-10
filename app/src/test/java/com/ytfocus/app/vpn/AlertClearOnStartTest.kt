package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* lane/alert-clear-on-start. NOT COMPILED, NOT RUN.
   Rig: after a revoke (alert id 2) and a user restart the service ran, but the "filter stopped" alert stayed 14 s and more. In the code the only clear of ids 2 and 3 on the start path is
   the one after establish() and the proxy check, at the very end of onStartCommand; the earlier one (takeShown) removes the watchdog's own alert only. The user's own Start already
   makes the alert stale the moment the start is accepted (startForeground done), so it goes then, before the CA load, proxy bind and establish. A watchdog or boot start stays as it was:
   nobody pressed anything, and the alert must stay until the filter really runs. Same texts, same ids. */
class AlertClearOnStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = File("src/main/java/com/ytfocus/app/$p").readText().replace(Regex("\\s+"), "")

    @Test fun aStartTheUserPressedClearsTheStaleAlertsAtOnce() {
        assertTrue(StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog = false, fromBoot = false))
    }

    @Test fun aWatchdogOrBootStartKeepsTheAlertUntilTheFilterRuns() {
        assertFalse(StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog = true, fromBoot = false))
        assertFalse(StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog = false, fromBoot = true))
        assertFalse(StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog = true, fromBoot = true))
    }

    @Test fun theEarlyClearSitsBetweenStartForegroundAndTheSlowSteps() {
        val s = src("vpn/YtVpnService.kt").substringAfter("overridefunonStartCommand(")
        val fg = s.indexOf("startForegroundCompat(buildRunningNotification(nm))")
        val early = s.indexOf("if(StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog,fromBoot))StopAlert.clear(this)")
        val proxy = s.indexOf("valproxyOk=ensureProxy()")
        assertTrue("startForeground, early clear and ensureProxy must all be there in this order ($fg/$early/$proxy)", fg in 0 until early && early < proxy)
        assertTrue("the failed foreground start returns before the early clear", s.substring(fg, early).contains("returnSTART_NOT_STICKY"))
    }

    @Test fun theFinalClearAfterEstablishStaysAndTheIdsAreUnchanged() {
        val s = src("vpn/YtVpnService.kt")
        assertTrue(s.contains("isRunning.value=true") && s.substringAfter("isRunning.value=true").substringBefore("valcm=").contains("StopAlert.clear(this)"))
        assertEquals(listOf(2, 3), StopAlert.alertsToClear(started = true))
    }
}
