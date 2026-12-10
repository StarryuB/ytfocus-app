package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/tz-ux-review. In the wizard, step 3 ("Turn on") showed nothing when the service refused to start (no Chrome or Cromite, certificate
 * unreadable, VPN failure): the button did nothing visible, a dead end on first run. Home shows these errors; the wizard must too.
 * RED: setupServiceError does not exist. NOT RUN (no gradle by instruction).
 */
class SetupServiceErrorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun browserMissingShownOnTheVpnStep() {
        assertEquals(R.string.browser_missing, setupServiceError(3, R.string.browser_missing, localShown = false))
        assertEquals(R.string.ca_failed, setupServiceError(3, R.string.ca_failed, localShown = false))
    }
    @Test fun nothingOnOtherStepsOrWithoutError() {
        assertNull(setupServiceError(3, null, localShown = false))
        for (s in listOf(1, 2, 4, 5)) assertNull(setupServiceError(s, R.string.browser_missing, localShown = false))
    }
    @Test fun noDuplicateOfTheWizardsOwnDeniedAndFailedLines() {
        assertNull(setupServiceError(3, R.string.vpn_denied, localShown = true))
        assertNull(setupServiceError(3, R.string.vpn_denied, localShown = false))
        assertNull(setupServiceError(3, R.string.vpn_failed, localShown = true))
        assertEquals(R.string.vpn_failed, setupServiceError(3, R.string.vpn_failed, localShown = false))
    }
    @Test fun screenFeedsTheServiceErrorIntoTheBody() {
        val f = java.io.File("src/main/java/com/ytfocus/app/ui/SetupScreen.kt").let { if (it.exists()) it else java.io.File("app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt") }
        val s = f.readText()
        assertTrue(s.contains("YtVpnService.lastError.collectAsState"))
        assertTrue(s.contains("setupServiceError("))
        assertTrue(s.contains("browserMissingAction("))
    }

    @Test fun localRefusalOrFailureWinsOverOlderServiceError() {
        assertNull(setupServiceError(3, R.string.browser_missing, localShown = false, localError = true))
        assertNull(setupServiceError(3, R.string.ca_failed, localShown = true, localError = true))
        assertEquals(R.string.ca_failed, setupServiceError(3, R.string.ca_failed, localShown = false, localError = false))
    }

    @Test fun deniedLineIsStaleOnceRunning() {
        assertTrue(deniedStillShown(true, false))
        assertFalse(deniedStillShown(true, true))
        assertFalse(deniedStillShown(false, false))
    }
}
