package com.ytfocus.app.vpn

import java.util.Random
import org.junit.Assert.*
import org.junit.Test

/* Deterministic model of the start-failure path: seed x event sequence over the real StartFailPolicy / NoBrowserCount / StartGate.
   The model mirrors YtVpnService.failStart: schedule what retryDelayMs says, then disarm (which cancels the alarm) if a Stop came in meanwhile. */
class StartGateFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class Model {
        var armed = true; var alarm = false; var stop = false
        var count = 0; var last: Long? = null; var now = 1_000_000L
        var userFailAlerts = 0; var userFails = 0
        fun disarm() { armed = false; alarm = false }
        fun miss(fromWatchdog: Boolean, fromBoot: Boolean): Boolean {
            val before = count
            val n = NoBrowserCount.next(count, last, now)
            if (n != count) { count = n; last = now }
            if (StartGate.disarmsOnMissingBrowser(fromWatchdog, n, fromBoot)) disarm()
            return n != before
        }
        fun failStart(fromWatchdog: Boolean, fromBoot: Boolean, systemStart: Boolean, noBrowser: Boolean, lockdown: Boolean) {
            val d = StartFailPolicy.retryDelayMs(armed, fromWatchdog, fromBoot, noBrowser, stop)
            if (d != null) alarm = true
            if (stop) disarm()
            val a = StartFailPolicy.lockdownAlert(lockdown, fromWatchdog, armed, fromBoot, systemStart)
            if (!fromWatchdog && !fromBoot && !systemStart && lockdown) { userFails++; if (a) userFailAlerts++ }
        }
    }

    @Test fun invariantsHoldForEverySeedAndEventSequence() {
        for (seed in 1L..300L) {
            val r = Random(seed); val m = Model()
            for (step in 0 until 60) {
                m.now += when (r.nextInt(4)) { 0 -> 0L; 1 -> 20_000L; 2 -> r.nextInt(300_000).toLong(); else -> 300_000L + r.nextInt(600_000) }
                val tag = "seed $seed step $step"
                when (r.nextInt(6)) {
                    0 -> { m.stop = true; m.disarm() }                     /* user Stop */
                    1 -> { m.stop = false; m.armed = true }                /* user Start accepted: arm */
                    else -> {
                        val kind = r.nextInt(4)                            /* 0 user, 1 watchdog, 2 boot, 3 system */
                        val fw = kind == 1; val fb = kind == 2; val sys = kind == 3
                        val nb = r.nextBoolean(); val lock = r.nextBoolean()
                        if (StartGate.watchdogStartAllowed(fw, m.armed)) {
                            if (nb && (fw || fb)) {
                                val before = m.count; val lastBefore = m.last; val nowT = m.now
                                val counted = m.miss(fw, fb)
                                if (lastBefore != null && before > 0 && nowT - lastBefore < NoBrowserCount.MIN_GAP_MS) assertFalse("$tag: a miss under 5 min after the last counted one counts", counted)
                            } else if (nb) m.disarm()                      /* user / system start with no browser disarms at once */
                            if (r.nextInt(3) == 0) m.stop = true           /* Stop arrives while the start is failing */
                            val armedBefore = m.armed
                            m.failStart(fw, fb, sys, nb, lock)
                            assertFalse("$tag: a Stop must leave no alarm", m.stop && m.alarm)
                            if (nb && fb && armedBefore && !m.stop) assertTrue("$tag: boot retry for no-browser waits >= 60 s", StartFailPolicy.retryDelayMs(true, false, true, true, false)!! >= 60_000L)
                        }
                    }
                }
                assertFalse("$tag: stopped but alarm pending", m.stop && m.alarm)
            }
            assertEquals("seed $seed: a user start that fails under lockdown alerts at once", m.userFails, m.userFailAlerts)
        }
    }

    @Test fun userStartFailUnderLockdownAlertsWhateverElse() {
        for (armed in listOf(true, false)) assertTrue(StartFailPolicy.lockdownAlert(true, false, armed, false, false))
    }
    @Test fun stopNeverLeavesARetry() {
        for (armed in listOf(true, false)) for (fw in listOf(true, false)) for (fb in listOf(true, false)) for (nb in listOf(true, false))
            assertNull(StartFailPolicy.retryDelayMs(armed, fw, fb, nb, stopRequested = true))
    }
    @Test fun missesUnderFiveMinutesNeverCount() {
        for (seed in 1L..200L) {
            val r = Random(seed); var c = 0; var last: Long? = null; var t = 5_000_000L
            repeat(80) {
                t += r.nextInt(400_000).toLong()
                val n = NoBrowserCount.next(c, last, t)
                if (last != null && t - last!! < NoBrowserCount.MIN_GAP_MS) assertEquals("seed $seed", c, n)
                else assertEquals("seed $seed", c + 1, n)
                if (n != c) { c = n; last = t }
            }
        }
    }
}
