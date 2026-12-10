package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* ACTION_STOP returns without startForeground(). Sent with startForegroundService to a dead instance it ends in ForegroundServiceDidNotStartInTime. */
class StopStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun stopIsNotAForegroundStart() { assertFalse(StopPolicy.needsForegroundStart(isStop = true)) }
    @Test fun startIsAForegroundStart() { assertTrue(StopPolicy.needsForegroundStart(isStop = false)) }
}
