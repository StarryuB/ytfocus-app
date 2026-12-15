package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * A running-filter tick that was dispatched just before a crash or rebuild restart alarm was set must not replace that alarm with the 5 minute tick.
 * Model (RestartAlarm) plus source pins on Watchdog.schedule, Watchdog.disarm and the running branch of WatchdogReceiver.
 * Expected on the commit with the inert seam (no state, not wired):
 *   restartAlarmSetAfterTheTickFiredIsNewer FAIL, anAlarmThatFiredIsNotNewerThanItself PASS, disarmForgetsThePendingAlarm FAIL,
 *   scheduleRemembersTheAlarmOnlyWhenOneWasSet FAIL, theRunningTickLeavesANewerAlarmAlone FAIL.
 * Expected on the fix: all PASS. Not compiled, not run.
 */
class HealthyTickRaceTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @After fun reset() { RestartAlarm.set(0L) }
    private val wd: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }

    @Test fun restartAlarmSetAfterTheTickFiredIsNewer() {
        val tickBegan = 100_000L
        RestartAlarm.set(tickBegan + 3_000L)   /* crash restart, RESTART_MS after the dispatch */
        assertTrue(RestartAlarm.newerPending(tickBegan))
    }

    @Test fun anAlarmThatFiredIsNotNewerThanItself() {
        RestartAlarm.set(100_000L)
        assertFalse("the tick of this very alarm began at its due time or later", RestartAlarm.newerPending(100_000L))
        assertFalse(RestartAlarm.newerPending(100_050L))
    }

    @Test fun disarmForgetsThePendingAlarm() {
        val d = SrcPin.between(wd, "fundisarm(ctx:Context,keepWantsOn:Boolean=false){", "@android.annotation.SuppressLint")
        assertTrue(d.contains("RestartAlarm.set(0L)"))
        assertTrue("the cancel runs first and nothing re-marks an alarm after it", SrcPin.count(d, "RestartAlarm.set(") == 1 && d.indexOf("RestartAlarm.set(0L)") > d.indexOf(".cancel(pi(ctx))"))
    }

    @Test fun scheduleRemembersTheAlarmOnlyWhenOneWasSet() {
        val s = SrcPin.between(wd, "internalfunschedule(", "classWatchdogReceiver")
        assertTrue("an alarm that could not be set must not look pending", s.contains("if(kind!=AlarmKind.NONE)RestartAlarm.set(at)"))
    }

    @Test fun theRunningTickLeavesANewerAlarmAlone() {
        val r = SrcPin.between(wd, "if(YtVpnService.isRunning.value){", "valdown=Watchdog.bumpDown(ctx)")
        val gate = r.indexOf("if(RestartAlarm.newerPending(android.os.SystemClock.elapsedRealtime()))return")
        val plan = r.indexOf("valplan=WatchdogInterval.plan(")
        val resched = r.indexOf("Watchdog.schedule(ctx,plan.delayMs,plan.exact)")
        assertTrue("gate=$gate plan=$plan resched=$resched", gate in 0 until resched && plan in 0 until gate)
    }
}
