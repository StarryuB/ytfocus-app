package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.*
import org.junit.Test

/* The "VPN permission reset" notice (id 3) sits on the DEFAULT-importance info channel. A start that fails for missing consent posts it again; without
   setOnlyAlertOnce every repeat makes a sound while the first one is still shown. Every other alert-like post in the service is silent on repeat. */
class ConsentNoticeOncePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun body(): String {
        val s = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        return SrcPin.between(s, "privatefunnotifyConsentMissing(){", "privatefunnotifyCaFailed()")
    }
    @Test fun consentNoticeAlertsOnlyOnce() {
        assertTrue(body().contains(".setAutoCancel(true).setOnlyAlertOnce(true)"))
    }
    @Test fun consentNoticeStaysOnTheOneId() {
        val b = body()
        assertEquals(1, SrcPin.count(b, "nm.notify(3,"))
        assertEquals(1, SrcPin.count(b, "setOnlyAlertOnce(true)"))
    }
}
