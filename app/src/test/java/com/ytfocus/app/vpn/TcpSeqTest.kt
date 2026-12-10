package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/proxy-tcp2: which RST a flow believes (RFC 5961 style: only one whose sequence number is inside the receive window). Pure. */
class TcpSeqTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val M = 0xFFFFFFFFL
    @Test fun exactNextSequenceIsInside() = assertTrue(TcpUtil.rstInWindow(5000, 5000))
    @Test fun lastByteOfTheWindowIsInsideAndTheNextIsNot() { assertTrue(TcpUtil.rstInWindow(5000 + 65534, 5000)); assertFalse(TcpUtil.rstInWindow(5000 + 65535, 5000)) }
    @Test fun behindTheWindowIsOutside() { assertFalse(TcpUtil.rstInWindow(4999, 5000)); assertFalse(TcpUtil.rstInWindow(0, 5000)) }
    @Test fun farAheadIsOutside() = assertFalse(TcpUtil.rstInWindow(5000 + 3_000_000L, 5000))
    @Test fun worksAcrossTheWrapAround() {
        assertTrue(TcpUtil.rstInWindow(10, M - 5)); assertTrue(TcpUtil.rstInWindow(M - 5, M - 5)); assertFalse(TcpUtil.rstInWindow(M - 6, M - 5)); assertFalse(TcpUtil.rstInWindow(70_000, M - 5))
    }
}
