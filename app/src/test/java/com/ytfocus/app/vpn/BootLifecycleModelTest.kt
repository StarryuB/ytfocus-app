package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/boot-lifecycle-model. Seeded event model of the service lifecycle over the pure policies:
 * user start, boot/update start, always-on (system) start, watchdog tick, crash or task removed, user stop, revoke, link change.
 * Oracle: the state table in docs/RC_CHECKLIST.md A6 and the StopPolicy/StartFailPolicy/CrashRestart docs
 * (a user Stop is final until the next user Start; a start that fails under lockdown is retried or tells the user; a crash while armed restarts in 3 s).
 * Pure JVM. Written, NOT yet run (no gradle on the host).
 */
class BootLifecycleModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class W {
        var up = false; var armed = false; var stopRequested = false; var lockdown = false; var alwaysOn = false
        var alarmPending = false; var lockdownAlert = false; var down = 0
    }
    private enum class Origin { USER, BOOT, SYSTEM, STICKY, WATCHDOG }   /* SYSTEM = Always-on (non-null intent), STICKY = the system restarting the service with a null intent */

    /** one start attempt; [ok] false = it fails (no browser, CA, establish refused) */
    private fun start(w: W, o: Origin, ok: Boolean, ctx: String) {
        val fromWd = o == Origin.WATCHDOG; val fromBoot = o == Origin.BOOT; val sys = o == Origin.SYSTEM || o == Origin.STICKY
        if (!w.up && !StartGate.watchdogStartAllowed(fromWd, w.armed)) { assertEquals("only a watchdog start can be refused $ctx", Origin.WATCHDOG, o); assertTrue("refused after Stop $ctx", !w.armed); return }
        if (!w.up && !StartGate.stickyStartAllowed(o != Origin.STICKY, w.armed)) { assertEquals("only a null-intent start can be refused by the sticky gate $ctx", Origin.STICKY, o); assertTrue("refused while disarmed $ctx", !w.armed); assertFalse("a refused sticky start opens nothing $ctx", w.up); return }
        if (StartGate.step(w.up) == StartGate.Step.NOTHING) return
        w.stopRequested = false
        if (ok) { w.up = true; w.armed = true; w.alarmPending = true; w.down = 0; if (w.lockdownAlert) w.lockdownAlert = false; return }
        // failure path, same order as YtVpnService.failStart
        val delay = StartFailPolicy.retryDelayMs(w.armed, fromWd, fromBoot, false, w.stopRequested, sys)
        if (delay != null) w.alarmPending = true
        if (fromWd && w.armed) w.alarmPending = true   /* the alarm receiver scheduled the next tick before it started the service */
        if (fromWd) w.down++
        if (StartFailPolicy.lockdownAlert(w.lockdown, fromWd, w.armed, fromBoot, sys)) w.lockdownAlert = true
        w.up = false
        if (w.lockdown && !w.up) {
            val told = w.lockdownAlert
            val retry = w.armed && w.alarmPending
            assertTrue("a failed start under lockdown is retried or the user is told: origin=$o armed=${w.armed} $ctx", told || retry)
        }
    }

    @Test fun anyEventSequenceKeepsStopFinalCrashRestartsAndLockdownNeverSilent() {
        for (seed in 1L..60L) {
            val rnd = java.util.Random(seed); val w = W(); w.lockdown = rnd.nextBoolean(); w.alwaysOn = rnd.nextBoolean()
            var userStopped = false
            val log = StringBuilder("seed $seed")
            for (step in 0 until 300) {
                val e = rnd.nextInt(10); log.append(" $e")
                val ctx = log.toString()
                when (e) {
                    0 -> { start(w, Origin.USER, rnd.nextInt(4) != 0, ctx); userStopped = false }   /* a user Start, even a failed one, ends the Stop */
                    1 -> start(w, Origin.BOOT, rnd.nextInt(3) != 0, ctx)
                    2 -> start(w, if (rnd.nextBoolean()) Origin.SYSTEM else Origin.STICKY, rnd.nextInt(3) != 0, ctx)
                    3 -> if (w.armed && w.alarmPending) { w.alarmPending = false; val wasUp = w.up; start(w, Origin.WATCHDOG, rnd.nextInt(3) != 0, ctx); if (wasUp) w.alarmPending = true }   // the alarm fires: it is spent; a tick that finds the service up sets the next one, a failed one is handled in start()
                    4 -> {   // user Stop (the app's button). With always-on the button opens VPN settings instead: nothing changes.
                        if (AlwaysOn.stopAction(AlwaysOn.Status(w.alwaysOn, w.lockdown)) == AlwaysOn.StopAction.STOP) {
                            w.stopRequested = true; w.armed = false; w.alarmPending = false; w.up = false; w.lockdownAlert = false; userStopped = true
                            assertFalse("a Stop warns nobody $ctx", StopPolicy.shouldWarn(w.stopRequested, true))
                            assertFalse(ctx, StopPolicy.shouldWarnOnRevoke(true, true, true))
                            assertNull("no crash restart after Stop $ctx", CrashRestart.delayMs(w.armed, true, userStopped))
                        } else assertEquals(AlwaysOn.StopAction.OPEN_VPN_SETTINGS, AlwaysOn.stopAction(AlwaysOn.Status(true, w.lockdown)))
                    }
                    5 -> if (w.up) {   // crash or task removed while running, nobody asked
                        val d = CrashRestart.delayMs(w.armed, true, w.stopRequested)
                        assertEquals("armed crash restarts in ${RebuildGate.RESTART_MS} $ctx", if (w.armed && !w.stopRequested) RebuildGate.RESTART_MS else null, d)
                        w.up = false; if (d != null) w.alarmPending = true
                        assertTrue("warned only when the user did not stop $ctx", StopPolicy.shouldWarn(w.stopRequested, true) == !w.stopRequested)
                    }
                    6 -> if (w.up) {   // revoked by the system or another VPN
                        w.up = false
                        assertEquals(ctx, !w.stopRequested, StopPolicy.shouldWarnOnRevoke(w.stopRequested, true, true))
                    }
                    7 -> { // link change: rebuild only while armed and not stopping
                        val should = RebuildGate.shouldTearDownOnLinkChange(w.armed, true, false, w.stopRequested)
                        assertEquals(ctx, w.armed && !w.stopRequested, should)
                    }
                    8 -> { // the system tells the recorded always-on flag; freshness
                        val fresh = AlwaysOn.isFresh(0L, rnd.nextInt(48) * 3_600_000L, w.up)
                        val s = AlwaysOn.applyFreshness(AlwaysOn.Status(w.alwaysOn, w.lockdown), fresh)
                        assertEquals("lockdown is never dropped by age $ctx", w.lockdown, s.lockdown)
                    }
                    else -> { // the Home line for lockdown
                        val show = LockdownNote.show(w.lockdown, w.up, w.armed, w.down)
                        if (w.lockdown && !w.up && !w.armed) assertTrue("a stopped or given-up filter under lockdown says why $ctx", show)
                        if (w.lockdown && !w.up && w.armed && w.down >= LockdownEscape.AFTER) { assertTrue(ctx, show); assertTrue(ctx, LockdownEscape.shouldAlert(true, w.down)) }
                        if (w.up) assertFalse(ctx, show)
                    }
                }
                if (userStopped && !w.armed && !w.up) {
                    // Stop is final: nothing but a user start may bring the filter back
                    assertFalse("watchdog cannot restart after Stop $ctx", StartGate.watchdogStartAllowed(true, w.armed))
                    assertNull("no boot retry after Stop $ctx", StartFailPolicy.retryDelayMs(w.armed, false, true, false, true))
                }
            }
        }
    }

    @Test fun everyStartFailureCombinationEitherAlertsOrHasAWayBack() {
        // exhaustive table: lockdown + failed start, armed or not, per origin
        for (armed in listOf(true, false)) for (o in Origin.values()) {
            val fromWd = o == Origin.WATCHDOG; val fromBoot = o == Origin.BOOT; val sys = o == Origin.SYSTEM || o == Origin.STICKY
            val alert = StartFailPolicy.lockdownAlert(true, fromWd, armed, fromBoot, sys)
            val delay = StartFailPolicy.retryDelayMs(armed, fromWd, fromBoot, false, false, sys)
            val tickPending = armed && fromWd   // only the alarm that just fired: its receiver scheduled the next tick. A system start has no tick to rely on (force-stop clears the alarm), it needs the retry
            assertTrue("origin=$o armed=$armed: alert=$alert delay=$delay", alert || delay != null || tickPending)
            if (o == Origin.USER) assertTrue("a user start is never retried, so it alerts", alert)
        }
    }
    @Test fun aNullIntentStartIsRefusedExactlyWhileDisarmedAndEveryOtherOriginIsNotAskedTheQuestion() {
        for (armed in listOf(true, false)) for (o in Origin.values()) {
            val allowed = StartGate.stickyStartAllowed(o != Origin.STICKY, armed)
            assertEquals("origin=$o armed=$armed", o != Origin.STICKY || armed, allowed)
        }
    }
}
