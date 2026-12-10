package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Doze review (lane vpn-doze-review). From release-ready-r11 13a11d97: canScheduleExactAlarms exists from API 31, so the call is guarded by SDK_INT >= 31
   (AlarmKindTest covers scheduleAlarm itself). Also pins the two AlarmManager calls: both are the AllowWhileIdle forms, never plain set/setExact (Doze would hold those). */
class ExactAlarmApiTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val wd = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }.first { it.exists() }.readText().filterNot { it.isWhitespace() }
    @Test fun theApi31CallIsGuardedBySdkInt() = assertTrue(wd.contains("{android.os.Build.VERSION.SDK_INT>=31&&am.canScheduleExactAlarms()}"))
    @Test fun bothAlarmsAreAllowWhileIdle() {
        assertTrue(wd.contains("am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,pi(ctx))"))
        assertTrue(wd.contains("am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,at,pi(ctx))"))
        assertFalse(wd.contains("am.set(")); assertFalse(wd.contains("am.setExact("))
    }
}
