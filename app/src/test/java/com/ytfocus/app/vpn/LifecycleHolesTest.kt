package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Lifecycle audit of YtVpnService + Watchdog (lane vpn-lifecycle2). Two real holes found by reading every state change:
   1. A teardown nobody asked for (tun or proxy thread died, or the system destroys the service while it runs) left the next restart to the watchdog's tick. While the filter runs that tick is
      WatchdogInterval.RUNNING_MS = 5 min (the comment in recoverAfterCrash said "within a minute"): up to 5 min of unfiltered browsing, or no network at all under lockdown.
      The IPv4 rebuild already pulls the alarm to RebuildGate.RESTART_MS; these two paths did not.
   2. The link check that follows establish() ran before Watchdog.arm(): shouldTearDownOnLinkChange needs the watchdog armed, so on the first start (not armed yet) a change in that window was dropped
      and the callback's early calls (tunRunning still false) never came again. */
class LifecycleHolesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }
    private fun body(start: String, end: String): String { val i = flat.indexOf(start); assertTrue("$start exists", i >= 0); val j = flat.indexOf(end, i + start.length); assertTrue("$end follows", j > i); return flat.substring(i, j) }

    @Test fun anUnaskedTeardownOfARunningFilterRestartsSoon() {
        assertEquals(RebuildGate.RESTART_MS, CrashRestart.delayMs(armed = true, wasRunning = true, userStopped = false))
    }
    @Test fun noQuickRestartWhenTheUserStoppedOrTheWatchdogIsOffOrNothingRan() {
        assertNull(CrashRestart.delayMs(armed = false, wasRunning = true, userStopped = false))
        assertNull(CrashRestart.delayMs(armed = true, wasRunning = true, userStopped = true))
        assertNull("a failed start already chose its own retry (failStart)", CrashRestart.delayMs(armed = true, wasRunning = false, userStopped = false))
    }
    @Test fun theCrashRecoveryPullsTheAlarmForwardBeforeTearDown() {
        val b = body("privatefunrecoverAfterCrash(", "overridefunonStartCommand")
        val a = b.indexOf("CrashRestart.delayMs("); val t = b.indexOf("tearDown(onlyRun=ep)")
        assertTrue("recoverAfterCrash asks CrashRestart", a >= 0)
        assertTrue("before notifyStoppedIfUnexpected (it sets stopRequested) and tearDown", a < b.indexOf("notifyStoppedIfUnexpected(ep=ep)") && a < t)
        assertTrue("and schedules it", b.contains("Watchdog.schedule(this,"))
    }
    @Test fun onDestroyPullsTheAlarmForwardBeforeItSpendsTheStoppedFlag() {
        val b = body("overridefunonDestroy()", "}}")
        val a = b.indexOf("CrashRestart.delayMs(")
        assertTrue("onDestroy asks CrashRestart", a >= 0)
        assertTrue("before notifyStoppedIfUnexpected, which sets stopRequested", a < b.indexOf("notifyStoppedIfUnexpected()"))
        assertTrue(b.contains("Watchdog.schedule(this,"))
    }
    @Test fun theLinkCheckAfterEstablishRunsOnceTheWatchdogIsArmed() {
        val b = body("overridefunonStartCommand(", "privatefunbuildRunningNotification(")
        val arm = b.indexOf("Watchdog.arm(this,")
        assertTrue(arm >= 0)
        assertTrue("a checkRebuild() after arm: shouldTearDownOnLinkChange needs the armed watchdog", b.indexOf("checkRebuild()", arm) > arm)
    }
}
