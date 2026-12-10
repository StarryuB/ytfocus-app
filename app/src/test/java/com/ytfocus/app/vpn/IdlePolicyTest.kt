package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/proxy-tcp4: how long a silent flow lives. */
class IdlePolicyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun youtubeNamesGetTheShortLimitEverythingElseTheLong() {
        assertEquals(1, IdlePolicy.limitMs("www.youtube.com", 1, 2)); assertEquals(1, IdlePolicy.limitMs("rr1---sn-abc.googlevideo.com", 1, 2))
        assertEquals(2, IdlePolicy.limitMs("example.org", 1, 2)); assertEquals(2, IdlePolicy.limitMs(null, 1, 2))
    }
    @Test fun theDefaultsAreFiveMinutesAndThirtyMinutes() {
        val b = TcpBridge({ }, java.io.ByteArrayOutputStream(), 1)
        try { assertEquals(300_000, b.idleKillMs); assertEquals(30 * 60_000, b.idleKillOtherMs) } finally { b.shutdown() }
    }
}
