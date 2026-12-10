package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* On API 31+ the system may hold back a foreground-service notification for about 10 s. The running notification carries the Stop button,
   so it asks to be shown at once. setForegroundServiceBehavior is API 31 and minSdk is 30: it must sit behind an SDK check. */
class NotifImmediateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg c: String) = c.map(::File).first { it.exists() }.readText()
    private fun svc() = read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() }
    private fun builder() = svc().substringAfter("privatefunbuildRunningNotification(").substringBefore("privatefunstartForegroundCompat")

    @Test fun runningNotificationAsksToShowImmediately() {
        assertTrue(builder().contains("setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)"))
    }
    @Test fun theCallIsBehindAnSdk31Check() {
        val b = builder()
        val call = b.indexOf("setForegroundServiceBehavior(")
        val guard = b.indexOf("SDK_INT>=31")
        assertTrue("call missing", call >= 0); assertTrue("guard missing", guard in 0 until call)
    }
    /** Pins. */
    @Test fun minSdkIsBelow31SoTheGuardIsNeeded() {
        val g = read("build.gradle.kts", "app/build.gradle.kts")
        assertTrue(Regex("minSdk\\s*=\\s*(\\d+)").find(g)!!.groupValues[1].toInt() < 31)
    }
    @Test fun oneBuilderStillBuildsTheRunningNotification() {
        val s = svc()
        assertEquals(1, s.split("Notification.Builder(this,CHANNEL_ID)").size - 1)
        val b = builder()
        assertTrue(b.contains(".setOnlyAlertOnce(true)")); assertTrue(b.contains(".setOngoing(true)")); assertTrue(b.endsWith("}") || b.contains("returnbuilder.build()"))
    }
    /** Battery: the manifest asks for no battery-optimization exemption (docs: a foreground service keeps the app out of App Standby; Play restricts the request). */
    @Test fun noBatteryOptimizationExemptionIsRequested() {
        val m = read("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        assertFalse(m.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }
}
