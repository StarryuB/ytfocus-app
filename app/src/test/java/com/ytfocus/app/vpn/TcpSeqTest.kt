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

    /* The receive window is not always 65535: upWindow() gives 32768 at a 128 MiB heap and 24576 at 96 MiB, and the RST
       check at TcpBridge.handle must use the flow's own window, or an RST beyond it (stale, from an earlier connection on
       the same ports) kills a live flow on a small-heap phone. */
    @Test fun theRstWindowIsTheFlowsOwnWindowNotTheConstant() {
        assertTrue("inside a 24576 window", TcpUtil.rstInWindow(5000 + 24575, 5000, 24576))
        assertFalse("beyond a 24576 window", TcpUtil.rstInWindow(5000 + 24576, 5000, 24576))
        val flat = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")
        assertTrue("the call site passes the flow window", flat.contains("TcpUtil.rstInWindow(seq,f.rcvNxt,upWindow().toLong())"))
    }
}
