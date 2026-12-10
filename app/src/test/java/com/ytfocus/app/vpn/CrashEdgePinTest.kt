package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import com.ytfocus.app.SrcRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* Edge cases of the crash-restart back-off, from reading the code.
   (1) The counter resets only when a watchdog tick finds the service running (or on the Start button, a boot, an update). Pinned as guards.
   (2) One alarm at a time: every schedule() uses the same PendingIntent (request code 77, UPDATE_CURRENT), so the latest call replaces the earlier one. Pinned as a guard.
   (3) A Stop that lands between CrashRestart.delayMs (stopRequested still false) and Watchdog.schedule disarms first and then the crash alarm is set: the alarm outlives the Stop. failStart already re-checks after its schedule (Critic15VpnTest, point 16); the two crash paths did not. RED.
   (4) The counter lives in the watchdog SharedPreferences, excluded from cloud backup and device transfer, and reset at boot and after an update. Pinned as guards. Source pins. */
class CrashEdgePinTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val wd: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }

    @Test fun bothCrashPathsRecheckTheStopAfterSchedulingTheAlarm() {
        assertEquals("recoverAfterCrash and onDestroy", 2, SrcPin.count(svc, "Watchdog.schedule(this,it);if(stopRequested)Watchdog.disarm(this)}"))
    }

    @Test fun theRunningTickIsWhatResetsTheCounter() {
        val r = SrcPin.between(wd, "classWatchdogReceiver:BroadcastReceiver(){", "classReplaceReceiver")
        val run = r.indexOf("if(YtVpnService.isRunning.value){Watchdog.resetDown(ctx)")
        val bump = r.indexOf("Watchdog.bumpDown(ctx)")
        assertTrue("a tick that finds it running resets, before the down branch bumps", run in 0 until bump)
        assertTrue("a watchdog start keeps the count (only the Start button resets)", svc.contains("Watchdog.arm(this,resetDown=ArmPolicy.userStart(intent!=null,intent?.action,fromWatchdog))"))
    }

    @Test fun everyAlarmUsesTheSamePendingIntent() {
        assertTrue(wd.contains("PendingIntent.getBroadcast(ctx,77,Intent(ctx,WatchdogReceiver::class.java),PendingIntent.FLAG_UPDATE_CURRENT"))
        assertEquals("one PendingIntent factory in the watchdog", 1, SrcPin.count(wd, "PendingIntent.getBroadcast("))
        assertEquals("both alarm kinds use it", 2, SrcPin.count(wd, "AlarmManager.ELAPSED_REALTIME_WAKEUP,at,pi(ctx))"))
    }

    @Test fun theCounterSurvivesAProcessDeathButNotABootOrAnUpdate() {
        assertTrue(wd.contains("valn=SafePrefs.int(p,DOWN,0)+1"))
        for (cls in listOf("classReplaceReceiver", "classBootReceiver")) {
            val b = SrcPin.between(wd, cls, "BootStart.run(")
            assertTrue("$cls resets the counter before its first start", b.contains("Watchdog.resetDown(ctx)"))
        }
        for (k in listOf("cloud-backup", "device-transfer")) {
            val x = SrcRoot.file("src/main/res/xml/data_extraction_rules.xml").readText()
            val part = x.substringAfter("<$k>").substringBefore("</$k>")
            assertTrue("$k excludes the shared preferences", part.contains("<exclude domain=\"sharedpref\"/>"))
        }
        assertTrue(SrcRoot.file("src/main/AndroidManifest.xml").readText().contains("android:allowBackup=\"false\""))
    }
}
