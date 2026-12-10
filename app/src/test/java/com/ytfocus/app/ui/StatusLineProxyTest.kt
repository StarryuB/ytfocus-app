package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test

/** home-status-honest. NOT COMPILED, NOT RUN (gradle paused); tools/home-status-honest-test.js pins the wiring and was run. */
class StatusLineProxyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun proxyWhileRunningIsOnIdle() { assertEquals(StatusLine.ON_IDLE, homeStatusLine(true, true, false, false, proxy = true)) }
    @Test fun noProxyStaysOn() { assertEquals(StatusLine.ON, homeStatusLine(true, true, false, false, proxy = false)) }
    @Test fun certProblemStillWins() { assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(true, false, false, false, proxy = true)) }
    @Test fun stoppedIsOffWhateverTheProxy() { assertEquals(StatusLine.OFF, homeStatusLine(false, true, false, false, proxy = true)) }
}
