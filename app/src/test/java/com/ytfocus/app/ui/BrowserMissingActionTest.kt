package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home shows the "Get Chrome" action only for the browser-missing error id (lane/last-error-id keeps lastError as an R.string id). Written without a gradle run. */
class BrowserMissingActionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun onlyTheBrowserMissingIdShowsTheAction() {
        assertTrue(browserMissingAction(R.string.browser_missing))
        assertFalse(browserMissingAction(R.string.vpn_failed))
        assertFalse(browserMissingAction(R.string.ca_failed))
        assertFalse(browserMissingAction(null))
    }
}
