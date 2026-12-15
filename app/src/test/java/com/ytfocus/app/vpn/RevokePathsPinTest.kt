package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Pins for docs/REVOKE_PATHS.md. Guards on the base, not RED: the revoke and tun-closed paths held up when read. */
class RevokePathsPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(rel: String): String =
        listOf(File("src/main/java/com/ytfocus/app/$rel"), File("app/src/main/java/com/ytfocus/app/$rel")).first { it.isFile }.readText()
    private fun flat(rel: String) = src(rel).filterNot { it.isWhitespace() }
    private val revoke: String by lazy { flat("vpn/YtVpnService.kt").substringAfter("overridefunonRevoke(").substringBefore("overridefunonDestroy(") }

    @Test fun onRevokeRecordsTheFlagsThenDisarmsThenWarnsThenTearsDown() {
        val rec = revoke.indexOf("AlwaysOn.record(")
        val dis = revoke.indexOf("Watchdog.disarm(this)")
        val warn = revoke.indexOf("notifyStoppedIfUnexpected(revoked=true)")
        val sup = revoke.indexOf("super.onRevoke()")
        val td = revoke.indexOf("tearDown()")
        assertTrue("all five steps present: $rec $dis $warn $sup $td", listOf(rec, dis, warn, sup, td).all { it >= 0 })
        assertTrue("flags, disarm (no restart can race the teardown), alert, super, teardown", rec < dis && dis < warn && warn < sup && sup < td)
    }

    @Test fun aRevokeNeverSchedulesOrArmsTheWatchdog() {
        assertFalse(revoke.contains("Watchdog.schedule("))
        assertFalse(revoke.contains("Watchdog.arm("))
        assertFalse(revoke.contains("CrashRestart"))
    }

    @Test fun aStrayAlarmAfterADisarmIsIgnoredByTheReceiver() {
        val w = src("vpn/Watchdog.kt")
        val onRecv = w.substringAfter("class WatchdogReceiver").substringAfter("override fun onReceive(").substringAfter("{").trimStart()
        /* the gate is armed-or-wanted: a stray alarm after a Stop has neither (Stop disarms and ends the choice), so it is
           still ignored; the wanted-but-unarmed case is the consent probe, which must run */
        assertTrue("the receiver's first statement is the armed-or-wanted gate", onRecv.startsWith("if (!Watchdog.isArmed(ctx) && !Watchdog.wantsOn(ctx)) return"))
        val sched = w.substringAfter("internal fun schedule(").substringBefore("\n    }\n")
        assertFalse("schedule never sets the armed flag, so a late alarm cannot re-arm a stopped watchdog", sched.contains("putBoolean("))
    }

    @Test fun aClosedOrUnreadableTunUnderARunningFilterNeedsRecovery() {
        val closed = TunReader({ -1 }, { true }); assertEquals(-1, closed.next(ByteArray(8)))
        assertEquals(TunExit.CLOSED, closed.exit); assertTrue(TunReader.needsRecovery(closed.exit))
        val broken = TunReader({ throw java.io.IOException("EBADF") }, { true }); assertEquals(-1, broken.next(ByteArray(8)))
        assertEquals(TunExit.ERROR, broken.exit); assertTrue(TunReader.needsRecovery(broken.exit))
        val stopped = TunReader({ -1 }, { false }); stopped.next(ByteArray(8))
        assertEquals("a read that fails after the teardown is a Stop, not a crash", TunExit.STOPPED, stopped.exit)
        assertFalse(TunReader.needsRecovery(stopped.exit))
    }

    @Test fun afterARevokeTheLockdownNoteShowsAndTheWarnPolicyHolds() {
        assertTrue("revoke disarmed the watchdog, lockdown recorded, filter off: Home explains the blocked network", LockdownNote.show(lockdown = true, running = false, watchdogArmed = false))
        assertFalse("no lockdown: no note", LockdownNote.show(lockdown = false, running = false, watchdogArmed = false))
        assertTrue(StopPolicy.shouldWarnOnRevoke(stopRequested = false, wasRunning = true, tunnelUp = true))
        assertFalse("the recovery thread already set stopRequested: the revoke adds no second alert", StopPolicy.shouldWarnOnRevoke(stopRequested = true, wasRunning = false, tunnelUp = true))
    }

    @Test fun theRevokeAlertIsTheSharedStoppedAlertOnId2() {
        val n = flat("vpn/YtVpnService.kt").substringAfter("privatefunnotifyStoppedIfUnexpected(").substringBefore("privatefunnotifyConsentMissing(")
        assertTrue(n.contains("nm.notify(2,"))
        assertTrue(n.contains("NotifTargets.pending(this,NotifTargets.HOME,start=true)"))
    }
}
