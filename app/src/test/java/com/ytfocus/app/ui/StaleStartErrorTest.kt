package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A start error is cleared on resume when its cause is gone: browser installed, certificate installed. RED: staleStartError does not exist. NOT run. */
class StaleStartErrorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun browserMissingClearsWhenABrowserIsThere() {
        assertTrue(staleStartError(R.string.browser_missing, browserPresent = true, caInstalled = null))
        assertFalse(staleStartError(R.string.browser_missing, browserPresent = false, caInstalled = true))
    }
    @Test fun caFailedClearsOnlyWhenTheStoreSaysInstalled() {
        assertTrue(staleStartError(R.string.ca_failed, browserPresent = false, caInstalled = true))
        assertFalse(staleStartError(R.string.ca_failed, browserPresent = true, caInstalled = false))
        assertFalse("unreadable store keeps the error", staleStartError(R.string.ca_failed, browserPresent = true, caInstalled = null))
    }
    @Test fun otherErrorsAndNoErrorStay() {
        for (e in listOf(R.string.vpn_failed, R.string.vpn_denied, null)) assertFalse("$e", staleStartError(e, browserPresent = true, caInstalled = true))
    }
}
