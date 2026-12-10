package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class StopPolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun unexpectedStopWarns() { assertTrue(StopPolicy.shouldWarn(false, true)) }
    @Test fun userStopDoesNotWarn() { assertFalse(StopPolicy.shouldWarn(true, true)) }
    @Test fun neverStartedDoesNotWarn() { assertFalse(StopPolicy.shouldWarn(false, false)) }
}
