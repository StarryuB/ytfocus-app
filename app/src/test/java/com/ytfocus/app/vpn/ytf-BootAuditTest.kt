package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BootAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val vpn = "src/main/java/com/ytfocus/app/vpn/"
    private val wdRaw by lazy { read(vpn + "Watchdog.kt", "app/" + vpn + "Watchdog.kt") }
    private val wd by lazy { wdRaw.filterNot { it.isWhitespace() } }
    private val manifest by lazy { read("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml") }
    private fun res(d: String) = read("src/main/res/$d/strings.xml", "app/src/main/res/$d/strings.xml")

    /* the watchdog alarm must not depend on the wall clock: a user who sets the date back a day would otherwise get the restart a day late */
    @Test fun alarmIsRelativeToElapsedRealtime() {
        assertTrue(wd.contains("ELAPSED_REALTIME_WAKEUP"))
        assertTrue(wd.contains("SystemClock.elapsedRealtime()"))
        assertFalse("wall-clock alarm", wd.contains("RTC_WAKEUP"))
        assertFalse("wall-clock time base", wd.contains("System.currentTimeMillis()+delayMs"))
    }

    /* lockdown: no network for the browser while the filter is down */
    @Test fun lockdownNeverBacksOffBeyondOneMinute() {
        for (n in 1..12) assertEquals("down #$n", Watchdog.INTERVAL_MS, WatchdogBackoff.delayMs(n, lockdown = true))
    }
    @Test fun withoutLockdownTheBackoffStillGrows() {
        assertEquals(60_000L, WatchdogBackoff.delayMs(1)); assertEquals(120_000L, WatchdogBackoff.delayMs(2)); assertEquals(600_000L, WatchdogBackoff.delayMs(9))
    }
    @Test fun receiverPassesTheRecordedLockdown() { assertTrue(wd.contains("vallockdown=AlwaysOn.status(ctx,ctx.packageName).lockdown")); assertTrue(wd.contains("valdown=Watchdog.bumpDown(ctx)")); assertTrue(wd.contains("WatchdogBackoff.delayMs(down,lockdown)")) }

    /* boot and update restarts: no alarm means no restart, the user must hear it (same own alert as the tick) */
    @Test fun bootAndReplaceReceiversCheckTheAlarmTheySet() {
        val i = wd.indexOf("classReplaceReceiver"); val j = wd.indexOf("enumclassAlarmKind")
        assertTrue(i in 0 until j)
        val region = wd.substring(i, j)
        assertEquals(2, Regex("noAlarm\\(").findAll(region).count())
    }
    @Test fun noAlarmTextIsTrueAtBootToo() {
        for (d in listOf("values", "values-vi")) { val r = res(d); assertFalse(d, r.contains("The filter is running, but")) ; assertFalse(d, r.contains("Bộ lọc đang chạy nhưng")) }
    }

    /* pin: the app is not direct-boot aware, so BOOT_COMPLETED arrives after unlock when the prefs are readable */
    @Test fun noDirectBootAwareComponent() {
        assertFalse(manifest.contains("directBootAware")); assertFalse(manifest.contains("LOCKED_BOOT_COMPLETED"))
        assertTrue(manifest.contains("android.intent.action.BOOT_COMPLETED")); assertTrue(manifest.contains("android.intent.action.MY_PACKAGE_REPLACED"))
    }
}
