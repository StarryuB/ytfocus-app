package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * Deterministic model of who reads the sequence number of a bridge RST, and when. The bridge's own data writer advances sndNxt before a segment leaves;
 * another thread (upload pump, tun loop) may send the RST. A client believes an RST only if its sequence is inside its receive window (TcpUtil.rstInWindow).
 * OLD: the RST's seq was read before the output lock, so a segment sent in between left the RST one segment short: the client ignored it.
 * NEW: it is read under the output lock, at the moment the RST is built. Model of the code, not a rig run. NOT COMPILED, NOT RUN by the author.
 */
class TcpWindowRaceAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MASK = 0xFFFFFFFFL

    private class Sim(start: Long) {
        var sndNxt = start; var clientRcvNxt = start
        /** the data writer: sndNxt moves first, the segment reaches the client later (under the output lock) */
        fun advance(n: Int) { sndNxt = (sndNxt + n) and 0xFFFFFFFFL }
        fun deliver(upTo: Long) { clientRcvNxt = upTo }
    }

    @Test fun oldReadBeforeTheLockIsIgnoredByTheClientWhenASegmentSlipsIn() {
        for (start in listOf(1000L, 0xFFFFFF00L)) {
            val s = Sim(start)
            val rstSeq = s.sndNxt                         /* killer reads the seq outside the lock */
            s.advance(1400); s.deliver(s.sndNxt)          /* the writer sends one segment meanwhile */
            assertFalse("start=$start: an RST one segment short is out of the client window", TcpUtil.rstInWindow(rstSeq, s.clientRcvNxt))
        }
    }

    @Test fun newReadUnderTheLockIsAcceptedWhicheverThreadGetsTheLockFirst() {
        for (start in listOf(1000L, 0xFFFFFF00L)) {
            /* the killer takes the lock after the segment left */
            val a = Sim(start); a.advance(1400); a.deliver(a.sndNxt)
            assertTrue("after: start=$start", TcpUtil.rstInWindow(a.sndNxt, a.clientRcvNxt))
            /* the killer takes the lock after the writer advanced sndNxt but before that segment is sent: seq is ahead by one segment, still inside the window */
            val b = Sim(start); b.advance(1400)
            assertTrue("between: start=$start", TcpUtil.rstInWindow(b.sndNxt, b.clientRcvNxt))
            /* no segment at all */
            val c = Sim(start)
            assertTrue("none: start=$start", TcpUtil.rstInWindow(c.sndNxt, c.clientRcvNxt))
        }
    }

    @Test fun anyNumberOfSegmentsInFlightUpToOneWindowStaysInsideTheWindow() {
        val s = Sim(5)
        repeat(46) { s.advance(1400) }                     /* 46 x 1400 = 64400 bytes sent but not yet seen by the client */
        assertTrue(TcpUtil.rstInWindow(s.sndNxt, s.clientRcvNxt))
        s.advance(1400 * 2)                                 /* past one 65535 window ahead: no sender may be that far ahead of what the client has */
        assertFalse(TcpUtil.rstInWindow(s.sndNxt, s.clientRcvNxt))
    }
}
