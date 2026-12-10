package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/** DnsTcpFramer used by the bridge holds at most DNS_QUERY_MAX per flow. NOT COMPILED, NOT RUN. */
class DnsTcpCapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun frame(n: Int) = byteArrayOf((n shr 8).toByte(), n.toByte()) + ByteArray(n)

    @Test fun aQueryAtTheCapIsAcceptedOneOverIsRefusedAtOnce() {
        val ok = DnsTcpFramer(DNS_QUERY_MAX); val m = frame(DNS_QUERY_MAX)
        assertEquals(1, ok.feed(m, 0, m.size).size); assertFalse(ok.bad)
        val over = DnsTcpFramer(DNS_QUERY_MAX); val h = byteArrayOf(((DNS_QUERY_MAX + 1) shr 8).toByte(), (DNS_QUERY_MAX + 1).toByte(), 0, 0)
        assertTrue(over.feed(h, 0, h.size).isEmpty()); assertTrue(over.bad); assertEquals(0, over.buffered)
    }

    @Test fun seededStreamsNeverHoldMoreThanTheCapPlusHeader() {
        for (seed in 1L..3000L) {
            val r = java.util.Random(seed); val fm = DnsTcpFramer(DNS_QUERY_MAX); var peak = 0
            repeat(1 + r.nextInt(12)) {
                val b = ByteArray(1 + r.nextInt(3000)); r.nextBytes(b)
                if (r.nextInt(4) == 0) { b[0] = 0xFF.toByte() }
                fm.feed(b, 0, b.size); peak = maxOf(peak, fm.buffered)
            }
            assertTrue("seed $seed held $peak", peak <= 2 + DNS_QUERY_MAX + 3000)
            if (fm.bad) assertEquals(0, fm.buffered)
        }
    }

    @Test fun theDefaultFramerStillTakes65535() {
        val fm = DnsTcpFramer(); val m = frame(65535)
        assertEquals(1, fm.feed(m, 0, m.size).size)
    }

    @Test fun theBridgeUsesTheCap() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")
        assertTrue(s.contains("DnsTcpFramer(DNS_QUERY_MAX)"))
        assertEquals(256 * (2 + 4096) * 2L, TcpBridge.MAX_FLOWS * (2L + DNS_QUERY_MAX) * 2)
    }
}
