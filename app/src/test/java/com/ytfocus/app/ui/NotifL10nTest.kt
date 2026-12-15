package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* The foreground notification stayed in English after switching the app to
   Vietnamese (verified by screenshot on 1.21): the service's attachBaseContext
   froze the locale at creation and nothing rebuilt the notification. These
   tests pin the fix: fresh L10n.wrap per build plus a refresh action the
   activity fires after a language switch. */
class NotifL10nTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(path: String): String =
        listOf(path, "app/$path").map(::File).first { it.exists() }.readText()

    private val svc = read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
    private val act = read("src/main/java/com/ytfocus/app/MainActivity.kt")

    private fun body(src: String, fn: String): String {
        val i = src.indexOf(fn)
        assertTrue("$fn missing", i >= 0)
        return src.substring(i, src.indexOf("\n    private fun ", i + fn.length).let { if (it < 0) src.length else it })
    }

    @Test fun serviceDefinesAndHandlesRefreshAction() {
        assertTrue(svc.contains("ACTION_REFRESH_NOTIF = \"com.ytfocus.app.REFRESH_NOTIF\""))
        val handler = svc.indexOf("StartPolicy.kind(intent?.action) == StartPolicy.Kind.REFRESH")
        val earlyReturn = svc.indexOf("if (StartGate.step(vpnInterface != null) == StartGate.Step.NOTHING) {")
        assertTrue("refresh handler missing", handler >= 0)
        assertTrue("handler must run before the already-running early return", earlyReturn < 0 || handler < earlyReturn)
    }

    @Test fun runningNotificationUsesFreshWrap() {
        val b = body(svc, "private fun buildRunningNotification")
        assertTrue(b.contains("L10n.wrap(this)"))
        for (key in listOf("notif_channel_running", "notif_title", "stop_vpn"))
            assertTrue("$key not read from wrapped context", b.contains("c.getString(R.string.$key)"))
    }

    @Test fun alertsUseFreshWrap() {
        for (fn in listOf("private fun notifyStoppedIfUnexpected", "private fun notifyConsentMissing")) {
            val b = body(svc, fn)
            assertTrue("$fn must wrap", b.contains("L10n.wrap(this)"))
        }
    }

    @Test fun activityRefreshesServiceAfterLanguageSet() {
        val set = act.indexOf("L10n.set(this, lang)")
        val refresh = act.indexOf("YtVpnService.ACTION_REFRESH_NOTIF")
        assertTrue("L10n.set missing", set >= 0)
        assertTrue("refresh call missing after L10n.set", refresh > set)
    }

    /* lastError held a string made in the service's frozen locale, so Home kept the old language after a switch. It must hold the R.string id. */
    @Test fun lastErrorStoresResourceIdNotString() {
        assertTrue(svc.contains("val lastError = MutableStateFlow<Int?>(null)"))
        assertTrue("no getString may feed lastError", !Regex("lastError\\.value\\s*=\\s*getString").containsMatchIn(svc))
        /* every assignment is an R.string id, except two null resets: one when a new attempt begins, one after a successful start (6 ids since the proxy-not-usable branch) */
        val ids = Regex("lastError\\.value\\s*=\\s*(if \\((?:[^()]|\\([^()]*\\))*\\) )?R\\.string\\.").findAll(svc).count()
        assertTrue("ids=$ids", ids >= 4)
        assertEquals("two null resets: before an attempt and after a successful start", 2, Regex("lastError\\.value\\s*=\\s*null").findAll(svc).count())
        assertEquals(Regex("lastError\\.value\\s*=").findAll(svc).count(), ids + 2)
        val home = read("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
        assertTrue("Home must resolve the id with stringResource", home.contains("Label(stringResource(it)"))
        assertTrue("Home must not show the raw value", !home.contains("Label(vpnError!!"))
    }

    @Test fun notifKeysTranslatedInVietnamese() {
        fun strings(dir: String): Map<String, String> {
            val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
            val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            return re.findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
        }
        val en = strings("values"); val vi = strings("values-vi")
        for (k in listOf("notif_title", "stop_vpn", "notif_channel_running", "notif_channel_alerts",
                         "alert_stopped_title", "alert_stopped_text", "alert_consent_title", "alert_consent_text", "vpn_failed", "ca_failed", "browser_missing")) {
            assertTrue("$k missing in vi", vi.containsKey(k))
            assertEquals("$k identical in en and vi", false, en[k] == vi[k])
        }
    }
}
