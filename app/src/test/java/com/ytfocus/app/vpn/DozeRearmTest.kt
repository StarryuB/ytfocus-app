package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Pure tests (source pins and functions). RED before this lane: no receiver for the exact-alarm permission broadcast. */
class DozeRearmTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(p: String) = listOf("", "app/").map { File(it + p) }.first { it.exists() }.readText()

    @Test fun manifestListensForExactAlarmPermissionChange() {
        val m = read("src/main/AndroidManifest.xml").replace(Regex("\\s+"), " ")
        assertTrue(m.contains(".vpn.ExactAlarmReceiver"))
        assertTrue(m.contains("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"))
        assertTrue(m.contains("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_GRANTED"))
    }

    @Test fun receiverRearmsOnlyWhenArmedAndDown() {
        assertNull(rearmDelayMs(armed = false, running = false))
        assertNull(rearmDelayMs(armed = true, running = true))
        assertEquals(BOOT_RESTART_MS, rearmDelayMs(armed = true, running = false))
    }

    @Test fun receiverChecksTheAlarmItSets() {
        val w = read("src/main/java/com/ytfocus/app/vpn/Watchdog.kt").replace(Regex("\\s+"), "")
        val i = w.indexOf("classExactAlarmReceiver")
        assertTrue(i > 0)
        val body = w.substring(i)
        assertTrue(body.contains("WatchdogRestart.noAlarm("))
        assertTrue(body.contains("Watchdog.schedule(ctx,delay)"))
    }

    @Test fun backoffStepsAreOneTwoFourEightTenMinutes() {
        assertEquals(listOf(60_000L, 120_000L, 240_000L, 480_000L, 600_000L, 600_000L), (1..6).map { WatchdogBackoff.delayMs(it) })
        assertEquals(60_000L, WatchdogBackoff.delayMs(9, lockdown = true))
    }
}
