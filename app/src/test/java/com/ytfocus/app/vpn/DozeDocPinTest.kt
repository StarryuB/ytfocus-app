package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Docs must agree with the manifest on the exact-alarm permission. Android 12 and 12L pre-grant SCHEDULE_EXACT_ALARM to an app that declares it
   (only an Android 14 fresh install of an app targeting 13+ is denied by default, and the manifest caps the permission at API 32), and a user can turn it off. */
class DozeDocPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg rel: String): String = rel.map { File(it) }.first { it.isFile }.readText()
    private val checks: String by lazy { file("../docs/device-checks.md", "docs/device-checks.md") }

    /* RED on base: section 1 says "off by default on Android 12 and 12L", section G says "on by default". Wrong doc text, the code is not involved. */
    @Test fun deviceChecksDoesNotSayTheExactAlarmPermissionIsOffByDefaultOnAndroid12() {
        val flat = checks.replace(Regex("\\s+"), " ")
        assertFalse("section 1 contradicts section G", flat.contains("off by default on Android 12"))
        assertTrue("section G wording stays", flat.contains("on by default, the user can turn it off"))
    }

    @Test fun theManifestKeepsTheTwoExactAlarmPermissionsAndNoBatteryPrompt() {
        val m = file("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
        assertTrue(m.contains("android.permission.USE_EXACT_ALARM"))
        assertTrue(Regex("SCHEDULE_EXACT_ALARM\"\\s+android:maxSdkVersion=\"32\"").containsMatchIn(m))
        assertFalse("the battery step opens the settings list, it never asks for the direct exemption prompt", m.contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }

    @Test fun theWatchdogUsesOnlyTheAllowWhileIdleAlarms() {
        val w = file("src/main/java/com/ytfocus/app/vpn/Watchdog.kt", "app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt").filterNot { it.isWhitespace() }
        assertTrue(w.contains("am.setExactAndAllowWhileIdle(") && w.contains("am.setAndAllowWhileIdle("))
        for (bad in listOf("am.setExact(", "am.set(", "am.setRepeating(", "am.setInexactRepeating(", "am.setAlarmClock(", "am.setWindow("))
            assertFalse("$bad is deferred by Doze", w.contains(bad))
    }
}
