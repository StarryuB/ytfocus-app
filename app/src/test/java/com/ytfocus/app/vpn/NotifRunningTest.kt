package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* The running notification (ytfocus_vpn, LOW, foreground) is re-posted on language change, on swipe-away and on every start: each post
   must be silent (setOnlyAlertOnce) and come from the one builder, so nothing flickers or alerts twice. */
class NotifRunningTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg c: String) = c.map(::File).first { it.exists() }.readText()
    private fun svc() = read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() }
    private fun gradle() = read("build.gradle.kts", "app/build.gradle.kts", "build.gradle", "app/build.gradle")

    @Test fun runningNotificationAlertsOnlyOnce() {
        val b = svc().substringAfter("privatefunbuildRunningNotification(").substringBefore("privatefunstartForegroundCompat")
        assertTrue(b.contains(".setOnlyAlertOnce(true)"))
    }
    /** Pins. */
    @Test fun everyPostOfTheRunningIdUsesTheOneBuilder() {
        val s = svc()
        assertEquals(1, s.split("Notification.Builder(this,CHANNEL_ID)").size - 1)
        assertTrue(s.contains("nm.notify(1,buildRunningNotification(nm))"))
        assertFalse(Regex("notify\\(1,(?!buildRunningNotification)").containsMatchIn(s))
    }
    @Test fun runningNotificationIsOngoingLowAndPrivate() {
        val s = svc()
        val b = s.substringAfter("privatefunbuildRunningNotification(").substringBefore("privatefunstartForegroundCompat")
        assertTrue(b.contains(".setOngoing(true)"))
        assertTrue(b.contains("IMPORTANCE_LOW"))
        assertTrue(b.contains("VISIBILITY_SECRET"))
    }
    /** API 34+: the foreground type is passed explicitly (systemExempted, which Android allows for VPN apps, then specialUse); older APIs start without a type. */
    @Test fun foregroundTypeIsExplicitOnApi34() {
        val f = svc().substringAfter("privatefunstartForegroundCompat(").substringBefore("/*Apackage")
        assertTrue(f.contains("SDK_INT<34"))
        assertTrue(f.contains("startForeground(1,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)"))
        assertTrue(f.contains("startForeground(1,n,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)"))
        assertTrue(f.indexOf("SYSTEM_EXEMPTED") < f.indexOf("SPECIAL_USE"))
    }
    @Test fun targetAndCompileSdkAreAtLeast34() {
        val g = gradle()
        for (k in listOf("compileSdk", "targetSdk")) {
            val v = Regex(k + "\\s*=?\\s*(\\d+)").find(g)!!.groupValues[1].toInt()
            assertTrue("$k=$v", v >= 34)
        }
    }
}
