package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* After a reboot the system can forget the VPN consent; the service then only logged and the
   browser connected unfiltered with no visible sign. The consent-missing branch must post an
   alert that opens the app, with EN and VI wording. */
class ConsentAlertTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt",
               "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").map(::File).first { it.exists() }.readText()
    }
    private fun res(p: String): String =
        listOf("src/main/res/$p", "app/src/main/res/$p").map(::File).first { it.exists() }.readText()

    @Test fun consentMissingBranchNotifies() {
        val i = svc.indexOf("vpn consent missing"); assertTrue(i > 0)
        val branch = svc.substring(i, svc.indexOf("}", i))
        assertTrue("consent-missing branch must notify, not only log", branch.contains("notifyConsentMissing()"))
    }

    @Test fun consentNotificationOpensAppOnInfoChannel() {
        val f = svc.indexOf("private fun notifyConsentMissing()"); assertTrue(f > 0)
        val body = svc.substring(f, svc.indexOf("\n    }", f))
        assertTrue(body.contains("INFO_CHANNEL_ID"))
        assertTrue(body.contains("R.string.alert_consent_title"))
        assertTrue(body.contains("R.string.alert_consent_text"))
        assertTrue(body.contains("NotifTargets.pending("))
        assertTrue(body.contains("R.drawable.ic_stat"))
    }

    @Test fun consentStringsExistEnAndVi() {
        for (p in listOf("values/strings.xml", "values-vi/strings.xml")) {
            val x = res(p)
            assertTrue(p, x.contains("alert_consent_title"))
            assertTrue(p, x.contains("alert_consent_text"))
        }
    }
}
