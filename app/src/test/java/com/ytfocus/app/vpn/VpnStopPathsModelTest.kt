package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** stop-intent-paths: after the user's Stop there is no restart alarm, no "filter stopped" alert (id 2) and no foreground notification (id 1); a watchdog start already in flight is refused. Decision table over the real policy functions plus order pins on the Stop branch. */
class VpnStopPathsModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val bools = listOf(false, true)
    private val svc = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
    private val wd = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt")
    private fun stopBranch() = SrcPin.between(svc, "if(StartPolicy.kind(intent?.action)==StartPolicy.Kind.STOP){", "if(StartPolicy.kind(intent?.action)==StartPolicy.Kind.REFRESH)")

    @Test fun afterStopNothingWarnsAndNothingRestarts() {
        for (running in bools) for (tun in bools) for (armed in bools) {
            val tag = "running=$running tun=$tun armed=$armed"
            assertFalse(tag, StopPolicy.shouldWarn(stopRequested = true, wasRunning = running))
            assertFalse(tag, StopPolicy.shouldWarnOnRevoke(stopRequested = true, wasRunning = running, tunnelUp = tun))
            assertNull(tag, CrashRestart.delayMs(armed = armed, wasRunning = running, userStopped = true))
            assertNull(tag, TaskRemovedPolicy.rescheduleMs(running = running, stopRequested = true, armed = armed))
            for (est in bools) for (now in bools) assertFalse("$tag $est/$now", RebuildGate.shouldTearDownOnLinkChange(armed, est, now, stopRequested = true))
            assertFalse(tag, RebuildGate.shouldTearDownOnBrowserChange(armed, true, setOf("a"), setOf("b")))
        }
    }

    @Test fun aWatchdogStartThatRacesTheStopIsRefusedAndAUserStartIsNot() {
        assertFalse(StartGate.watchdogStartAllowed(fromWatchdog = true, armed = false))
        assertTrue(StartGate.watchdogStartAllowed(fromWatchdog = true, armed = true))
        assertTrue(StartGate.watchdogStartAllowed(fromWatchdog = false, armed = false))
        /* boot, update, exact-alarm change and the app opening need the armed flag too */
        assertNull(bootRestartDelayMs(armed = false)); assertNull(rearmDelayMs(armed = false, running = false)); assertNull(rearmDelayMs(armed = false, running = true))
    }

    @Test fun stopBranchOrderIsFlagThenDisarmThenTearDownThenForegroundThenStopSelf() {
        val b = stopBranch()
        val order = listOf("stopRequested=true", "Watchdog.disarm(this)", "tearDown(stopStartId=startId)", "stopForeground(STOP_FOREGROUND_REMOVE)", "stopSelf(startId)", "returnSTART_NOT_STICKY").map { b.indexOf(it) }
        assertTrue("a marker is missing: $order", order.all { it >= 0 })
        assertEquals("order", order.sorted(), order)
        assertFalse("a Stop must never call startForeground", b.contains("startForeground"))
    }

    @Test fun everyStopSenderUsesPlainStartServiceBecauseStopNeverCallsStartForeground() {
        assertFalse(StopPolicy.needsForegroundStart(isStop = true))
        val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
        assertTrue(home.contains("StopPolicy.needsForegroundStart(isStop=true)"))
        assertTrue(home.contains("ctx.startService(i)"))
        assertTrue("notification Stop action must be getService", svc.contains("PendingIntent.getService(this,1,Intent(this,YtVpnService::class.java).setAction(ACTION_STOP)"))
        assertFalse(svc.contains("getForegroundService"))
    }

    @Test fun disarmClearsTheFlagThenCancelsTheSameAlarmAndTheStuckAlerts() {
        val d = SrcPin.between(wd, "fundisarm(ctx:Context,keepWantsOn:Boolean=false){", "@android.annotation.SuppressLint")
        val f = d.indexOf("putBoolean(KEY,false)"); val c = d.indexOf(".cancel(pi(ctx))")
        assertTrue(f in 0 until c)
        assertTrue(d.contains("StopAlert.clearNoAlarm(ctx)")); assertTrue(d.contains("StopAlert.clearLockdownStuck(ctx)"))
        assertTrue("one pending intent for schedule and cancel", wd.contains("ctx,77,Intent(ctx,WatchdogReceiver::class.java)"))
    }

    /* The tick runs while an alarm is armed OR while the user's "on" survives without one (a consent the system took
       back): the second case is the probe that brings the filter back when the app-op allows a start again. */
    @Test fun everyReceiverAndTheTickRefuseWhenNothingIsArmedAndNothingWanted() {
        val r = SrcPin.between(wd, "classWatchdogReceiver:BroadcastReceiver(){", "classReplaceReceiver")
        assertTrue(r.contains("overridefunonReceive(ctx:Context,intent:Intent){if(!Watchdog.isArmed(ctx)&&!Watchdog.wantsOn(ctx))return"))
        assertTrue(wd.contains("bootRestartDelayMs(Watchdog.wantsOn(ctx))?:return"))
    }

    @Test fun stopAfterTheGateClosedStillRemovesTheNotificationAndEndsTheStart() {
        val b = stopBranch()
        assertTrue(b.contains("runCatching{stopForeground(STOP_FOREGROUND_REMOVE)}"))
        val ign = SrcPin.between(svc, "Log.w(TAG,\"watchdogstartafterStopignored\")", "returnSTART_NOT_STICKY")
        assertTrue("an ignored watchdog start satisfies startForeground, tears down, removes id 1 and ends itself", ign.contains("startForegroundCompat(") && ign.contains("tearDown(stopStartId=startId)") && ign.contains("stopForeground(STOP_FOREGROUND_REMOVE)") && ign.contains("stopSelf(startId)"))
    }

    @Test fun onlyFiveSitesDisarmTheWatchdogInTheService() {
        /* Stop, onRevoke, consent missing, CA failed too often, no browser twice: nothing else may turn the watchdog off.
           Four more calls sit behind `if (stopRequested)` in the failed-start and CrashRestart paths: a Stop that arrived meanwhile, so they are the Stop site again, not a sixth reason. svc is the whitespace-free flat source (SrcPin.flatOf), so the guarded-call pattern below carries no spaces either. */
        val all = Regex("""Watchdog\.disarm\(""").findAll(svc).count()
        val afterStop = Regex("""if\(stopRequested\)Watchdog\.disarm\(this\)""").findAll(svc).count()
        assertEquals(5, all - afterStop)
        /* the consent site is the one that ends the retry and keeps the user's "on"; every other reason ends both */
        assertEquals("only the consent site keeps the choice", 1, Regex("""Watchdog\.disarm\(this,keepWantsOn=true\)""").findAll(svc).count())
    }

    @Test fun aBrowserRemovalIsARebuildNotAStopAndPostsNoStoppedAlert() {
        assertTrue(RebuildGate.shouldTearDownOnBrowserChange(armed = true, stopRequested = false, established = setOf("chrome"), now = emptySet()))
        val b = SrcPin.between(svc, "privatefuncheckBrowserChange(){", "privatefun")
        assertTrue(b.contains("Watchdog.schedule(this,RebuildGate.RESTART_MS)") && b.contains("tearDown(onlyRun=ep)"))
        assertFalse("a rebuild does not call the stopped alert", b.contains("notifyStoppedIfUnexpected"))
    }
}
