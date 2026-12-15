package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * A prepare() that returns an Intent is two different failures, and they need opposite handling:
 *  - the ACTIVATE_VPN appop says no: the user never allowed the VPN. Only a tap in the app fixes it, the watchdog
 *    must stop retrying, and "VPN permission denied" is the truth;
 *  - the appop still says allow: the consent is there, the call just did not bind it (a start while the device is
 *    still locked, an OEM that answers late). The retry must continue and the user must not be told the permission
 *    was denied. establish() checks the same appop (frameworks/base Vpn.java establish()), so this distinction is
 *    the one the system itself makes.
 */
class ConsentAppOpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun theAppOpDecidesWhetherConsentIsReallyMissing() {
        assertTrue("the appop allows the VPN, so the consent is not what is missing", StartGate.consentIsTransient(appOpAllowed = true))
        assertFalse("the appop says no: only a tap in the app fixes it", StartGate.consentIsTransient(appOpAllowed = false))
    }

    @Test fun onlyARealRefusalDisarmsTheWatchdog() {
        assertFalse("a transient prepare keeps the retry alive", StartGate.disarmsWatchdogForConsent(consentMissing = true, appOpAllowed = true))
        assertTrue("a real refusal stops the retry", StartGate.disarmsWatchdogForConsent(consentMissing = true, appOpAllowed = false))
        assertFalse("no consent problem at all", StartGate.disarmsWatchdogForConsent(consentMissing = false, appOpAllowed = false))
    }

    private fun svc() = listOf(
        "src/main/java/com/ytfocus/app/vpn/YtVpnService.kt",
        "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        .map { File(it) }.first { it.isFile }.readText()

    @Test fun theServiceReadsTheSameAppOpEstablishChecks() {
        val s = svc()
        assertTrue("the same appop establish() checks", s.contains("android:activate_vpn"))
        assertTrue("the appop state is logged, so the next device run says which case it was", s.contains("appop ACTIVATE_VPN allowed="))
        val branch = s.substringAfter("if (VpnService.prepare(this) != null) {").substringBefore("return START_NOT_STICKY")
        assertTrue("denied only when the appop says no, and the message is the one the notification carries",
            branch.contains("if (StartGate.consentIsTransient(appOpAllowed = allowed)) R.string.vpn_failed else R.string.alert_consent_text"))
        assertTrue("the disarm depends on the appop",
            branch.contains("StartGate.disarmsWatchdogForConsent(consentMissing = true, appOpAllowed = allowed)"))
        assertTrue("the one-tap path is still offered", branch.contains("notifyConsentMissing()"))
    }
}
