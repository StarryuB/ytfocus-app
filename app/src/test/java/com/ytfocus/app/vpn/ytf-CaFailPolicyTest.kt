package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class CaFailPolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun firstSixFailuresKeepRetrying() {
        for (n in 1..6) { val d = CaFailPolicy.onFailure(n); assertFalse("failure $n must stay armed", d.disarm); assertFalse("failure $n must not alert yet", d.alert) }
    }
    @Test fun theSeventhFailureDisarmsAndAlertsOnce() {
        val d = CaFailPolicy.onFailure(7)
        assertTrue(d.disarm); assertTrue(d.alert)
    }
    @Test fun laterFailuresStayDisarmedWithoutAnotherAlert() {
        for (n in listOf(8, 9, 50)) { val d = CaFailPolicy.onFailure(n); assertTrue(d.disarm); assertFalse("alert only on the 7th", d.alert) }
    }
    @Test fun limitIsSix() { assertEquals(6, CaFailPolicy.MAX_RETRIES) }
}
