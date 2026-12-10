package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* failStart(stale = true): a tearDown on another thread ended the run while the start was still opening the tunnel.
   Causes, and the state each leaves for the stale branch (read from YtVpnService):
   - Stop:    stopRequested = true, watchdog disarmed.                     Nothing may come back.
   - Revoke:  notifyStoppedIfUnexpected(revoked) sets stopRequested, disarm. Nothing may come back; the alert is posted.
   - Crash:   a tun or proxy thread died while opening (recoverAfterCrash): stopRequested stays false (nobody was "running", no warn), armed stays.
   - Rebuild: checkRebuild tears down for a link or browser change: stopRequested false, armed.
   - Destroy: the system destroyed the service while it was starting: stopRequested false, armed.
   For the last three a boot or system start must be retried like any other failed boot or system start; a watchdog start has its next tick, a user start is not retried. Not compiled, not run. */
class StaleStartModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private enum class Cause(val stop: Boolean, val armed: Boolean) { STOP(true, false), REVOKE(true, false), CRASH(false, true), REBUILD(false, true), DESTROY(false, true) }
    private enum class Origin { USER, BOOT, SYSTEM, STICKY, WATCHDOG }
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }

    private fun delay(c: Cause, o: Origin, armed: Boolean = c.armed) =
        StartFailPolicy.staleRetryDelayMs(armed, o == Origin.WATCHDOG, o == Origin.BOOT, c.stop, o == Origin.SYSTEM || o == Origin.STICKY)

    @Test fun aStopOrARevokeNeverBringsTheFilterBack() {
        for (c in listOf(Cause.STOP, Cause.REVOKE)) for (o in Origin.values()) for (armed in listOf(true, false))
            assertNull("$c $o armed=$armed", delay(c, o, armed))
    }
    @Test fun aWatchdogStartHasItsTickAndAUserStartIsNotRetried() {
        for (c in listOf(Cause.CRASH, Cause.REBUILD, Cause.DESTROY)) { assertNull("$c", delay(c, Origin.WATCHDOG)); assertNull("$c", delay(c, Origin.USER)) }
    }
    @Test fun anUnarmedStartIsNeverRetried() {
        for (c in Cause.values()) for (o in Origin.values()) assertNull("$c $o", delay(c, o, armed = false))
    }
    @Test fun aBootOrSystemStartCutShortByACrashARebuildOrADestroyIsRetriedLikeAnyFailedBootStart() {
        for (c in listOf(Cause.CRASH, Cause.REBUILD, Cause.DESTROY)) for (o in listOf(Origin.BOOT, Origin.SYSTEM, Origin.STICKY))
            assertEquals("$c $o", BOOT_RESTART_MS, delay(c, o))
    }
    @Test fun theStaleBranchOfFailStartSchedulesThatRetryAndAStopThatArrivesMeanwhileTakesItBack() {
        val i = flat.indexOf("privatefunfailStart("); val b = flat.substring(i, flat.indexOf("privatefun", i + 10))
        val s0 = b.indexOf("if(stale){"); val st = b.substring(s0, b.indexOf("return}", s0))
        assertTrue(st, st.contains("StartFailPolicy.staleRetryDelayMs("))
        assertTrue(st, st.contains("Watchdog.schedule(this,"))
        assertTrue(st, st.contains("if(stopRequested)Watchdog.disarm(this)"))
    }
}
