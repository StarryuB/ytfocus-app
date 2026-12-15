package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** watchdog-model: the longest time the filter (or, with lockdown, the network) can stay off after each way the service ends, computed from the real timing functions, against the numbers the docs state. */
class VpnWatchdogModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MIN = 60_000L

    private fun doc(vararg names: String): String = names.map { File(it) }.first { it.isFile }.readText()

    /** Ticks while the service stays down and every restart fails: each tick bumps the down counter and schedules the next one. Returns the tick times (ms after the first tick). */
    private fun downTicks(n: Int, lockdown: Boolean): List<Long> {
        val out = ArrayList<Long>(); var t = 0L; var down = 0
        repeat(n) { down++; out.add(t); t += WatchdogBackoff.delayMs(down, lockdown) }
        return out
    }

    @Test fun healthyTickIsFiveMinutesAndLockdownKeepsOneMinute() {
        assertEquals(5 * MIN, WatchdogInterval.plan(running = true, armed = true, lockdown = false)!!.delayMs)
        assertEquals(MIN, WatchdogInterval.plan(running = true, armed = true, lockdown = true)!!.delayMs)
        assertNull(WatchdogInterval.plan(running = true, armed = false, lockdown = false))
        assertNull(WatchdogInterval.plan(running = false, armed = false, lockdown = true))
    }

    @Test fun backoffWhileDownIsOneTwoFourEightThenTenAndNeverMore() {
        assertEquals(listOf(1L, 2, 4, 8, 10, 10, 10).map { it * MIN }, (1..7).map { WatchdogBackoff.delayMs(it, false) })
        for (n in listOf(11, 12, 100, 1000, Int.MAX_VALUE)) assertEquals("down=$n", 10 * MIN, WatchdogBackoff.delayMs(n, false))
        for (n in 1..50) assertEquals(MIN, WatchdogBackoff.delayMs(n, true))
        for (n in listOf(0, -5)) assertEquals("down=$n", MIN, WatchdogBackoff.delayMs(n, false))
    }

    @Test fun lockdownEscapeAlertIsTheThirdDownTickAboutThreeMinutesIn() {
        val ticks = downTicks(6, lockdown = true)
        val first = (1..6).first { LockdownEscape.shouldAlert(true, it) }
        assertEquals(LockdownEscape.AFTER, first)
        assertEquals("third down tick, 2 min after the first", 2 * MIN, ticks[first - 1])
        assertFalse((1..20).any { LockdownEscape.shouldAlert(false, it) })
    }

    @Test fun worstCaseOffTimePerPath() {
        /* kill -9 or OOM of a healthy service: the next alarm was set by the running tick, so it is up to RUNNING_MS away */
        val killHealthy = WatchdogInterval.plan(true, true, false)!!.delayMs
        val killHealthyLockdown = WatchdogInterval.plan(true, true, true)!!.delayMs
        /* the service ends itself (crash thread, onDestroy while running, link or browser rebuild) */
        val selfEnd = CrashRestart.delayMs(armed = true, wasRunning = true, userStopped = false)
        /* swipe from Recents: a few seconds */
        val swipe = TaskRemovedPolicy.rescheduleMs(running = true, stopRequested = false, armed = true)
        /* reboot or update */
        val boot = bootRestartDelayMs(armed = true)
        assertEquals(5 * MIN, killHealthy); assertEquals(MIN, killHealthyLockdown)
        assertEquals(3_000L, selfEnd); assertEquals(5_000L, swipe); assertEquals(20_000L, boot)
        /* nothing may restart after the user's Stop, with the watchdog off, or when nothing ran */
        assertNull(CrashRestart.delayMs(true, true, true)); assertNull(CrashRestart.delayMs(false, true, false)); assertNull(CrashRestart.delayMs(true, false, false))
        assertNull(TaskRemovedPolicy.rescheduleMs(true, true, true)); assertNull(TaskRemovedPolicy.rescheduleMs(false, false, true)); assertNull(bootRestartDelayMs(false))
        /* a service that keeps dying: gaps grow but never past the cap */
        val gaps = downTicks(30, false).zipWithNext { a, b -> b - a }
        assertEquals(10 * MIN, gaps.maxOrNull()!!)
        /* every scheduled delay of the watchdog is bounded by 10 minutes */
        for (l in listOf(false, true)) for (r in listOf(false, true)) for (d in 1..40) {
            val p = WatchdogInterval.plan(r, true, l, d)!!
            assertTrue("running=$r lockdown=$l down=$d -> ${p.delayMs}", p.delayMs in 1..(10 * MIN))
        }
        assertNotNull(WatchdogInterval.plan(false, true, false, 1))
    }

    @Test fun theDocsStateTheHealthyServiceKillWindowAsFiveMinutes() {
        // The long guide moved to docs/GUIDE.md; gradle runs with app/ as the working directory, so the
        // path is one level up.
        val readme = doc("docs/GUIDE.md", "../docs/GUIDE.md", "../README.md")
        val battery = readme.lineSequence().first { it.startsWith("4. **Battery.**") }
        assertTrue("README battery paragraph must say a killed healthy service can be off for up to 5 minutes (60 s with lockdown): $battery", battery.contains("up to 5 minutes"))
        assertFalse("the first try is not always about a minute: a healthy service's next tick is 5 min away", battery.contains("the first try is about a minute later"))
    }

    @Test fun theRigCheckForKillNineAllowsFiveMinutes() {
        val checks = doc("docs/device-checks.md", "../docs/device-checks.md")
        val line = checks.lineSequence().first { it.contains("`kill -9` the app process while running") }
        assertFalse("kill -9 of a running service is found at the next tick (up to 5 min, 60 s under lockdown), not within 1 min: $line", line.contains("restarts the filter within 1 min"))
        assertTrue(line.contains("within 5 min"))
    }
}
