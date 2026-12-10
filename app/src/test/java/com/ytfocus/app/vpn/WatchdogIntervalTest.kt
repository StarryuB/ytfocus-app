package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* Watchdog interval table (running, armed, lockdown). Pure. UNRUN. */
class WatchdogIntervalTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun notArmedMeansNoAlarm() {
        for (r in listOf(true, false)) for (l in listOf(true, false)) assertNull(WatchdogInterval.plan(r, false, l))
    }
    @Test fun healthyRunningIsFiveMinutesAndExact() {
        val p = WatchdogInterval.plan(running = true, armed = true, lockdown = false)!!
        assertEquals(5 * 60_000L, p.delayMs); assertTrue("exact: an inexact alarm may not start the FGS after a process kill", p.exact)
        assertEquals(300_000L, WatchdogInterval.RUNNING_MS)
    }
    @Test fun lockdownKeepsSixtySecondsExactEvenWhenRunning() {
        for (r in listOf(true, false)) {
            val p = WatchdogInterval.plan(r, true, lockdown = true)!!
            assertEquals(60_000L, p.delayMs); assertTrue(p.exact)
        }
    }
    @Test fun downKeepsTheBackoffExact() {
        assertEquals(60_000L, WatchdogInterval.plan(false, true, false, 1)!!.delayMs)
        assertEquals(120_000L, WatchdogInterval.plan(false, true, false, 2)!!.delayMs)
        assertEquals(WatchdogBackoff.MAX_MS, WatchdogInterval.plan(false, true, false, 50)!!.delayMs)
        assertTrue(WatchdogInterval.plan(false, true, false, 3)!!.exact)
    }
    @Test fun preferExactFalseNeverCallsExact() {
        var exact = 0; var inexact = 0
        val k = scheduleAlarm(34, { true }, { exact++ }, { inexact++ }, preferExact = false)
        assertEquals(AlarmKind.INEXACT, k); assertEquals(0, exact); assertEquals(1, inexact)
    }
    @Test fun defaultStillPrefersExact() {
        var exact = 0
        assertEquals(AlarmKind.EXACT, scheduleAlarm(34, { true }, { exact++ }, { }))
        assertEquals(1, exact)
    }
}
