package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* After MY_PACKAGE_REPLACED the receiver starts the filter at once like BOOT_COMPLETED (same exemption, restrictions-bg-start);
   without VPN consent at boot only a notification is allowed: no activity may be launched from the background, and the
   service must stop at the missing consent instead of calling establish(). */
class BootConsentTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun code(f: String) = File("src/main/java/com/ytfocus/app/vpn/$f").readLines()
        .filterNot { it.trim().startsWith("/*") || it.trim().startsWith("*") || it.trim().startsWith("//") }.joinToString("\n")

    @Test fun replaceReceiverUsesBootStart() {
        val s = code("Watchdog.kt")
        val body = s.substringAfter("class ReplaceReceiver").substringBefore("class BootReceiver")
        assertTrue(body.contains("BootStart.run"))
    }
    @Test fun serviceNeverLaunchesAnActivity() {
        assertFalse(code("YtVpnService.kt").contains("startActivity("))
        assertFalse(code("Watchdog.kt").contains("startActivity("))
    }
    @Test fun missingConsentStopsBeforeEstablish() {
        val s = code("YtVpnService.kt")
        val consent = s.substringAfter("VpnService.prepare(this)").substringBefore("builder.establish()")
        assertTrue(consent.contains("return START_NOT_STICKY"))
    }
    @Test fun policyMissingConsentNeverStartsTheTun() {
        assertFalse(StartGate.mayEstablishWithConsent(browserFound = true, consentMissing = true))
        assertTrue(StartGate.mayEstablishWithConsent(browserFound = true, consentMissing = false))
        assertFalse(StartGate.mayEstablishWithConsent(browserFound = false, consentMissing = false))
    }
}
