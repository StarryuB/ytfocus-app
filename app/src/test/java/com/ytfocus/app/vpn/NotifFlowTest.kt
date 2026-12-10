package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Tapping a notification: which screen opens, with which PendingIntent, also when the app already runs. And what the texts may contain. */
class NotifFlowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun path(vararg c: String) = c.map(::File).first { it.exists() }
    private fun flat(rel: String) = path("src/main/$rel", "app/src/main/$rel").readText().filterNot { it.isWhitespace() }
    private val NEW_TASK = 0x10000000
    private val SINGLE_TOP = 0x20000000
    private val CLEAR_TOP = 0x04000000

    /* --- which screen a tap opens (the activity is exported: only whitelisted names count) --- */
    @Test fun noExtraOpensHome() = assertEquals("home", NotifTargets.screenFor(null, true))
    @Test fun homeExtraOpensHome() = assertEquals("home", NotifTargets.screenFor("home", true))
    @Test fun certExtraOpensTheCertificatePage() = assertEquals("cert", NotifTargets.screenFor("cert", true))
    @Test fun statusExtraOpensTheStatusPage() = assertEquals("status", NotifTargets.screenFor("status", true))
    @Test fun unknownOrEditorNamesFallBackToHome() {
        for (x in listOf("topic", "topics", "settings", "keywords", "", " cert", "CERT", "../cert", "cert\n", "x".repeat(10_000)))
            assertEquals("'$x'", "home", NotifTargets.screenFor(x, true))
    }
    @Test fun beforeSetupIsDoneEveryTapOpensTheWizard() {
        for (x in listOf(null, "home", "cert", "status", "junk")) assertEquals(x, "setup", NotifTargets.screenFor(x, false))
    }

    /* --- the PendingIntent --- */
    /** FLAG_UPDATE_CURRENT replaces the extras of an existing PendingIntent with the same request code, which would retarget a notification already posted. One code per screen. */
    @Test fun requestCodesDifferPerScreen() {
        val codes = listOf("home", "cert", "status").map { NotifTargets.requestCodeFor(it) }
        assertEquals(codes.toString(), codes.size, codes.toSet().size)
    }
    /** Without these a tap while the app runs stacks a second MainActivity over the first. */
    @Test fun tapIntentReusesTheRunningActivity() {
        assertEquals(NEW_TASK, NotifTargets.FLAGS and NEW_TASK)
        assertEquals(SINGLE_TOP, NotifTargets.FLAGS and SINGLE_TOP)
        assertEquals(CLEAR_TOP, NotifTargets.FLAGS and CLEAR_TOP)
    }
    @Test fun oneBuilderMakesEveryTapIntentImmutableWithTheScreenExtra() {
        val t = flat("java/com/ytfocus/app/vpn/NotifTargets.kt")
        assertTrue(t.contains("PendingIntent.getActivity("))
        assertTrue(t.contains("requestCodeFor(screen)"))
        assertTrue(t.contains("addFlags(FLAGS)"))
        assertTrue(t.contains("putExtra(EXTRA_SCREEN,screen)"))
        assertTrue(t.contains("PendingIntent.FLAG_UPDATE_CURRENTorPendingIntent.FLAG_IMMUTABLE"))
    }
    @Test fun noNotificationBuildsItsOwnActivityPendingIntent() {
        assertFalse("YtVpnService.kt", flat("java/com/ytfocus/app/vpn/YtVpnService.kt").contains("PendingIntent.getActivity("))
        /* WatchdogRestart opens the system VPN settings (a non-app target) with its own PendingIntent, once; every app screen goes through NotifTargets */
        assertEquals(1, Regex("PendingIntent\\.getActivity\\(").findAll(flat("java/com/ytfocus/app/vpn/WatchdogRestart.kt")).count())
        assertTrue(flat("java/com/ytfocus/app/vpn/WatchdogRestart.kt").contains("valopenApp=if(target!=null)PendingIntent.getActivity(ctx,id,target,"))
    }
    @Test fun theCertificateFailureAlertOpensTheCertificatePage() {
        assertTrue(flat("java/com/ytfocus/app/vpn/WatchdogRestart.kt")
            .contains("showCaFailed(ctx:Context)=post(ctx,ID,R.string.alert_stopped_title,R.string.ca_failed,NotifTargets.CERT)"))
    }

    /* --- the activity --- */
    @Test fun mainActivityIsSingleTop() {
        val x = path("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").readText()
        val i = x.indexOf("android:name=\".MainActivity\"")
        val tag = x.substring(i, x.indexOf(">", i))
        assertTrue(tag, tag.contains("android:launchMode=\"singleTop\""))
    }
    @Test fun aTapWhileTheAppRunsGoesThroughOnNewIntentAndTheWhitelist() {
        val m = flat("java/com/ytfocus/app/MainActivity.kt")
        assertTrue(m.contains("overridefunonNewIntent("))
        assertTrue(m.contains("getStringExtra(NotifTargets.EXTRA_SCREEN)"))
        assertTrue(m.contains("NotifTargets.screenFor("))
    }

    /* --- texts (privacy, decided earlier: no host, no keyword in any notification) --- */
    @Test fun notificationTextsComeFromStringResourcesOnly() {
        for (f in listOf("YtVpnService.kt", "WatchdogRestart.kt")) {
            val s = flat("java/com/ytfocus/app/vpn/$f")
            for (m in Regex("setContent(Title|Text)\\(([^)]*)\\)").findAll(s))
                assertTrue("$f: ${m.value}", Regex("^(c\\.getString\\(R\\.string\\.[a-z_]+|c\\.getString\\((title|text)Res)\$").containsMatchIn(m.groupValues[2]) || m.groupValues[2].startsWith("c.getString(R.string."))
        }
    }
    @Test fun notificationStringsNameNoHostInEitherLanguage() {
        for (dir in listOf("values", "values-vi")) {
            val x = path("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").readText()
            for (m in Regex("<string name=\"((?:alert|notif)_[a-z_]+|ca_failed)\"[^>]*>([^<]*)</string>").findAll(x))
                assertFalse("$dir ${m.groupValues[1]}: ${m.groupValues[2]}", Regex("(?i)youtube\\.com|youtu\\.be|googlevideo|://|www\\.").containsMatchIn(m.groupValues[2]))
        }
    }
}
