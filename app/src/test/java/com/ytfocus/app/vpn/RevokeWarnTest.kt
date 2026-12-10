package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** lane/vpn-revoke-notify. Another VPN (or the user) revokes ours: the browser then connects directly, so the "filter stopped" alert (id 2, alert_stopped) must show,
 *  also when the revoke lands while the start is still opening the tunnel (isRunning is not true yet). */
class RevokeWarnTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText() }

    @Test fun aRevokeOfARunningFilterWarns() = assertTrue(StopPolicy.shouldWarnOnRevoke(stopRequested = false, wasRunning = true, tunnelUp = true))
    @Test fun aRevokeAfterTheUserPressedStopDoesNotWarn() = assertFalse(StopPolicy.shouldWarnOnRevoke(stopRequested = true, wasRunning = true, tunnelUp = true))
    @Test fun aRevokeWithNothingUpDoesNotWarn() = assertFalse(StopPolicy.shouldWarnOnRevoke(stopRequested = false, wasRunning = false, tunnelUp = false))
    @Test fun aRevokeWhileTheTunnelIsOpeningButIsRunningIsNotYetTrueWarns() = assertTrue(StopPolicy.shouldWarnOnRevoke(stopRequested = false, wasRunning = false, tunnelUp = true))

    @Test fun onRevokeUsesTheRevokePolicyAndTheExistingAlertAndTearsDown() {
        val body = svc.substringAfter("override fun onRevoke").substringBefore("override fun onDestroy")
        assertTrue(body.contains("notifyStoppedIfUnexpected(revoked = true)"))
        assertTrue(body.contains("tearDown("))
        val n = svc.substringAfter("private fun notifyStoppedIfUnexpected").substringBefore("private fun notifyConsentMissing")
        assertTrue(n.contains("StopPolicy.shouldWarnOnRevoke("))
        assertTrue("same text as every other stop alert", n.contains("R.string.alert_stopped_text") && n.contains("R.string.alert_stopped_title"))
    }
}
