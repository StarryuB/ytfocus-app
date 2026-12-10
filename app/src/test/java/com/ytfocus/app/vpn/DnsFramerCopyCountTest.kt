package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/dns-class-in, DnsTcpFramer copy count. Counts bytes copied inside the framer through the copiedBytes seam, no timing.
 * RED on the seam commit (old code re-copies the whole buffer on every feed: 1 byte per feed of a 65535 B message copies about
 * 2.1 GB). GREEN after the buffer keeps an index and grows by doubling (about 2 x the message). Written from reading, NOT run.
 */
class DnsFramerCopyCountTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun w16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())

    @Test fun oneBytePerFeedOfTheLargestMessageCopiesAtMostAFewTimesItsSize() {
        val m = ByteArray(65535).also { Random(5).nextBytes(it) }; val s = w16(m.size) + m
        val fm = DnsTcpFramer(); var got: ByteArray? = null
        for (i in s.indices) { val o = fm.feed(s, i, 1); if (o.isNotEmpty()) got = o[0] }
        assertArrayEquals(m, got); assertEquals(0, fm.buffered)
        assertTrue("copied ${fm.copiedBytes} B for a ${s.size} B stream", fm.copiedBytes <= 6L * s.size)
    }

    @Test fun mssSizedFeedsAndManyMessagesStayLinear() {
        val rnd = Random(6); var s = ByteArray(0); val msgs = (1..300).map { ByteArray(12 + rnd.nextInt(2000)).also { x -> rnd.nextBytes(x) } }
        for (x in msgs) s += w16(x.size) + x
        val fm = DnsTcpFramer(); val got = ArrayList<ByteArray>(); var p = 0
        while (p < s.size) { val n = minOf(s.size - p, 1 + rnd.nextInt(1400)); got.addAll(fm.feed(s, p, n)); p += n }
        assertEquals(msgs.size, got.size); msgs.forEachIndexed { i, x -> assertArrayEquals("msg $i", x, got[i]) }
        assertTrue("copied ${fm.copiedBytes} B for a ${s.size} B stream", fm.copiedBytes <= 6L * s.size)
    }
}
