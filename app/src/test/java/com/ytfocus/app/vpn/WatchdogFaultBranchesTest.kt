package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fault branches of the watchdog: each one ends, and none repeats a notification. */
class WatchdogFaultBranchesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = File("src/main/java/com/ytfocus/app/$p").readText().replace(Regex("\\s+"), "")

    /* The lockdown notice (id 5) is posted by every watchdog tick from the third failed one on, 60 s apart in lockdown.
       A notice the user dismissed comes back each minute until the service runs. The other notices (stopped, no alarm, IPv6)
       are once per down episode, and so must this one be. */
    @Test fun lockdownStuckAlertIsPostedOncePerDownEpisode() {
        val flag = MemoryFlag(); var posts = 0
        repeat(5) { WatchdogRestart.lockdownStuck({ posts++ }, flag) }
        assertEquals("five failed ticks in one episode, one notice", 1, posts)
    }

    @Test fun aLockdownAlertThatFailedToPostIsTriedAgainOnTheNextTick() {
        val flag = MemoryFlag(); var attempts = 0; var fail = true
        repeat(3) { WatchdogRestart.lockdownStuck({ attempts++; if (fail) throw RuntimeException("no permission") }, flag) }
        assertEquals("every failed post is retried", 3, attempts)
        fail = false
        repeat(3) { WatchdogRestart.lockdownStuck({ attempts++; if (fail) throw RuntimeException("no permission") }, flag) }
        assertEquals("one good post ends the repeats", 4, attempts)
    }

    @Test fun theNextDownEpisodeGetsItsOwnLockdownAlert() {
        val flag = MemoryFlag(); var posts = 0
        repeat(3) { WatchdogRestart.lockdownStuck({ posts++ }, flag) }
        assertTrue("a running tick ends the episode", WatchdogRestart.takeShown(flag))
        repeat(3) { WatchdogRestart.lockdownStuck({ posts++ }, flag) }
        assertEquals(2, posts)
    }

    /* Expected GREEN: pins of branches that end cleanly. */
    @Test fun theExactAlarmReceiverListensToTheTwoPermissionBroadcastsOnly() {
        assertEquals(setOf(
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_GRANTED"), exactAlarmActions)
        val w = flat("vpn/Watchdog.kt")
        val r = w.substringAfter("classExactAlarmReceiver:BroadcastReceiver()").substringBefore("internalvalexactAlarmActions")
        assertTrue(r.contains("if(!exactAlarmActions.contains(intent.action))return"))
        assertTrue("with the filter off or running, nothing is scheduled", r.contains("rearmDelayMs(Watchdog.isArmed(ctx),YtVpnService.isRunning.value)?:return"))
        assertTrue(r.contains("Uncaught.guard(\"exactalarmreceiver\")"))
    }

    @Test fun theTickSchedulesTheNextAlarmBeforeItTriesToStartTheService() {
        val w = flat("vpn/Watchdog.kt")
        val r = w.substringAfter("classWatchdogReceiver:BroadcastReceiver()").substringBefore("classReplaceReceiver")
        val next = r.indexOf("Watchdog.schedule(ctx,WatchdogBackoff.delayMs(down,lockdown))")
        val start = r.indexOf("WatchdogRestart.attempt({ctx.startForegroundService(")
        assertTrue("next=$next start=$start", next in 0 until start)
        assertTrue("a refused start raises the alert once per episode through the shared flag", r.contains("Watchdog.alertFlag(ctx)"))
    }

    /* A sticky restart (null intent) after the user's Stop must not bring the filter back: Stop disarmed the watchdog, and
       the process may die between that disarm and the end of stopSelf. An armed watchdog, or any start that has an intent
       (the user's Start, Always-on's own intent), is not affected. */
    @Test fun aNullIntentRestartIsRefusedWhileTheWatchdogIsDisarmed() {
        assertTrue("sticky restart of a filter the user left on", StartGate.stickyStartAllowed(hasIntent = false, armed = true))
        assertTrue("the user's Start has an intent", StartGate.stickyStartAllowed(hasIntent = true, armed = false))
        assertTrue(StartGate.stickyStartAllowed(hasIntent = true, armed = true))
        assertTrue("after Stop nothing restarts the filter by itself", !StartGate.stickyStartAllowed(hasIntent = false, armed = false))
    }

    @Test fun theServiceAppliesTheStickyGateBeforeItOpensAnything() {
        val s = flat("vpn/YtVpnService.kt")
        val g = s.indexOf("StartGate.stickyStartAllowed(intent!=null,Watchdog.isArmed(this))")
        val step = s.indexOf("StartGate.step(vpnInterface!=null)")
        assertTrue("gate=$g step=$step", g in 0 until step)
    }
}
