package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* Model of a service that crashes while running, over one hour. Replica of the counter: the watchdog alarm that finds the service down adds 1, a run that lasts until a running tick (60 s after a start) resets it. [runMs] is how long each run lives; a start takes [startMs]. Each crash posts the id 2 alert. */
class CrashRestartModelTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val HOUR = 3_600_000L
    private val TICK = Watchdog.INTERVAL_MS

    private data class Result(val restarts: Int, val firstDelay: Long, val delays: List<Long>)

    private fun hour(runMs: Long, startMs: Long = 2_000L, lockdown: Boolean = false, backoff: Boolean = true): Result {
        var t = 0L; var down = 0; var n = 0; val delays = ArrayList<Long>()
        while (t < HOUR) {
            t += runMs                                   /* the service runs, then a thread dies */
            if (runMs >= TICK) down = 0                  /* a running tick found it up */
            val d = (if (backoff) CrashRestart.delayMs(true, true, false, down, lockdown) else CrashRestart.delayMs(true, true, false))!!
            delays.add(d)
            t += d + startMs; down++                     /* the alarm finds it down: counter + 1, then the start */
            n++
        }
        return Result(n, delays.first(), delays)
    }

    @Test fun theOldFixedDelayRestartsHundredsOfTimesAnHour() {
        val r = hour(runMs = 10_000L, backoff = false)
        assertTrue("restarts/hour ${r.restarts}", r.restarts > 200)
    }

    @Test fun aCrashThatRepeatsBacksOffToAboutTenRestartsAnHour() {
        val r = hour(runMs = 10_000L)
        assertTrue("restarts/hour ${r.restarts}", r.restarts in 5..12)
        assertEquals("the first crash still restarts at once", RebuildGate.RESTART_MS, r.firstDelay)
        assertTrue("delays never shrink while it keeps crashing", r.delays.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("never past the cap", r.delays.all { it <= WatchdogBackoff.MAX_MS })
    }

    @Test fun aRunThatSurvivesATickStartsOverAtThreeSeconds() {
        val r = hour(runMs = 5 * 60_000L)
        assertTrue("every delay is the fixed restart: ${r.delays.distinct()}", r.delays.all { it == RebuildGate.RESTART_MS })
    }

    @Test fun lockdownKeepsTheSixtySecondRetryNeverTheLongBackoff() {
        val r = hour(runMs = 10_000L, lockdown = true)
        assertTrue("restarts/hour ${r.restarts}", r.restarts in 40..62)
        assertTrue(r.delays.drop(1).all { it == Watchdog.INTERVAL_MS })
    }

    @Test fun neverFasterThanTheFixedRestartAndNullAfterAStop() {
        for (down in 0..12) assertTrue(CrashRestart.delayMs(true, true, false, down)!! >= RebuildGate.RESTART_MS)
        assertEquals(null, CrashRestart.delayMs(true, true, true, 5)); assertEquals(null, CrashRestart.delayMs(false, true, false, 5)); assertEquals(null, CrashRestart.delayMs(true, false, false, 5))
    }

    @Test fun theTickBoundarySeparatesACountedCrashFromAFreshOne() {
        /* the first running tick is TICK after a start: a run shorter than that is counted, a run that reaches it resets the counter (approximate: the model starts the clock at the end of the start) */
        val short = hour(runMs = TICK - 1)
        val long = hour(runMs = TICK)
        assertTrue("short runs back off: ${short.delays.take(4)}", short.delays.drop(1).first() > RebuildGate.RESTART_MS)
        assertTrue("runs that reach a tick restart at 3 s every time", long.delays.all { it == RebuildGate.RESTART_MS })
    }

    @Test fun twoCrashesFiveMinutesApartAreTwoFirstCrashes() {
        var down = 0
        val first = CrashRestart.delayMs(true, true, false, down)!!; down++          /* alarm finds it down: +1 */
        down = 0                                                                      /* it ran 5 min: a tick found it running */
        val second = CrashRestart.delayMs(true, true, false, down)!!
        assertEquals(RebuildGate.RESTART_MS, first); assertEquals(RebuildGate.RESTART_MS, second)
    }
}
