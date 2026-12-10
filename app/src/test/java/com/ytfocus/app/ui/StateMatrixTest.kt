package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.*
import org.junit.Test

/** home-state-matrix. NOT COMPILED, NOT RUN (gradle paused); tools/home-state-matrix-test.js pins the wiring and was run. */
class StateMatrixTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun aRunningFilterHasNoStartError() {
        assertNull(startErrorLine(running = true, denied = true, lastErrorId = R.string.vpn_failed))
        assertNull(startErrorLine(running = true, denied = false, lastErrorId = R.string.vpn_denied))
    }
    @Test fun refusalAndServiceDeniedAreOneLine() {
        assertEquals(R.string.vpn_denied, startErrorLine(running = false, denied = true, lastErrorId = R.string.vpn_denied))
    }
    @Test fun aFreshRefusalBeatsAnOlderServiceError() {
        assertEquals(R.string.vpn_denied, startErrorLine(running = false, denied = true, lastErrorId = R.string.browser_missing))
    }
    @Test fun otherwiseTheServiceErrorShows() {
        assertEquals(R.string.vpn_failed, startErrorLine(running = false, denied = false, lastErrorId = R.string.vpn_failed))
        assertNull(startErrorLine(running = false, denied = false, lastErrorId = null))
    }
    /* ui-state-matrix cells (tools/ui-state-matrix-test.js reads the code and requires these): NOT COMPILED, NOT RUN */
    @Test fun noConsentScreenBeatsARefusal() {
        assertEquals(R.string.vpn_failed, startErrorLine(running = false, denied = true, lastErrorId = null, noDialog = true))
    }
    @Test fun noConsentScreenBeatsAnOlderServiceError() {
        assertEquals(R.string.vpn_failed, startErrorLine(running = false, denied = false, lastErrorId = R.string.browser_missing, noDialog = true))
        assertEquals(R.string.vpn_failed, startErrorLine(running = false, denied = false, lastErrorId = R.string.ca_failed, noDialog = true))
    }
    @Test fun everyServiceErrorShowsAsItsOwnLineWhenNothingElseApplies() {
        assertEquals(R.string.ca_failed, startErrorLine(running = false, denied = false, lastErrorId = R.string.ca_failed))
        assertEquals(R.string.browser_missing, startErrorLine(running = false, denied = false, lastErrorId = R.string.browser_missing))
    }
}
