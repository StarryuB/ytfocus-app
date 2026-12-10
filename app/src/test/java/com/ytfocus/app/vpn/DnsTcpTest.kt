package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/fuzz-packets-r5, DNS over TCP framing and SERVFAIL. SYNTHETIC, pure JVM. Written, NOT yet run.
 * RED: DnsTcpFramer, DnsUtil.frame and DnsUtil.servfail do not exist yet.
 */
class DnsTcpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun name(vararg labels: String): ByteArray { var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(); return o + byteArrayOf(0) }
    private fun q(id: Int, type: Int, vararg labels: String): ByteArray =
        byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + name(*labels) + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    private fun fr(m: ByteArray) = byteArrayOf((m.size shr 8).toByte(), m.size.toByte()) + m

    @Test fun frameAddsTheTwoByteLength() {
        val m = q(1, 1, "a", "com"); val f = DnsUtil.frame(m)
        assertEquals(m.size + 2, f.size); assertEquals(m.size, ((f[0].toInt() and 0xFF) shl 8) or (f[1].toInt() and 0xFF)); assertArrayEquals(m, f.copyOfRange(2, f.size))
    }
    @Test fun oneMessageInOneFeed() {
        val fm = DnsTcpFramer(); val m = q(1, 1, "a", "com")
        val out = fm.feed(fr(m), 0, m.size + 2)
        assertEquals(1, out.size); assertArrayEquals(m, out[0]); assertEquals(0, fm.buffered); assertFalse(fm.bad)
    }
    @Test fun manyQueriesOnOneConnectionInOneFeed() {
        val ms = (1..5).map { q(it, 1, "n$it", "com") }; val all = ms.fold(ByteArray(0)) { a, m -> a + fr(m) }
        val out = DnsTcpFramer().feed(all, 0, all.size)
        assertEquals(5, out.size); ms.forEachIndexed { i, m -> assertArrayEquals(m, out[i]) }
    }
    @Test fun messageCutAnywhereIsHeldUntilTheRestArrives() {
        val m = q(9, 65, "www", "youtube", "com"); val f = fr(m)
        for (cut in 0..f.size) {
            val fm = DnsTcpFramer(); val a = fm.feed(f.copyOf(cut), 0, cut)
            if (cut < f.size) { assertTrue("cut $cut", a.isEmpty()); assertEquals(cut, fm.buffered); val b = fm.feed(f, cut, f.size - cut); assertEquals(1, b.size); assertArrayEquals(m, b[0]) }
            else { assertEquals(1, a.size) }
            assertEquals(0, fm.buffered); assertFalse(fm.bad)
        }
    }
    @Test fun oneByteAtATime() {
        val ms = (1..3).map { q(it, 1, "x$it", "org") }; val all = ms.fold(ByteArray(0)) { a, m -> a + fr(m) }
        val fm = DnsTcpFramer(); val got = ArrayList<ByteArray>(); for (i in all.indices) got += fm.feed(all, i, 1)
        assertEquals(3, got.size); ms.forEachIndexed { i, m -> assertArrayEquals(m, got[i]) }
    }
    @Test fun lengthZeroOrShorterThanAHeaderIsMalformed() {
        for (n in 0..11) { val fm = DnsTcpFramer(); val b = byteArrayOf(0, n.toByte()) + ByteArray(n); assertTrue(fm.feed(b, 0, b.size).isEmpty()); assertTrue("len $n", fm.bad) }
    }
    @Test fun afterAMalformedFrameNothingMoreComes() {
        val fm = DnsTcpFramer(); fm.feed(byteArrayOf(0, 0), 0, 2); assertTrue(fm.bad)
        val m = q(1, 1, "a", "com"); assertTrue(fm.feed(fr(m), 0, m.size + 2).isEmpty())
    }
    @Test fun goodMessageBeforeAMalformedOneIsStillReturned() {
        val m = q(1, 1, "a", "com"); val b = fr(m) + byteArrayOf(0, 0)
        val fm = DnsTcpFramer(); val out = fm.feed(b, 0, b.size); assertEquals(1, out.size); assertTrue(fm.bad)
    }
    @Test fun largestFrame65535IsAccepted() {
        val m = ByteArray(65535); m[4] = 0; m[5] = 1
        val f = fr(m); val fm = DnsTcpFramer(); val out = fm.feed(f, 0, f.size)
        assertEquals(1, out.size); assertEquals(65535, out[0].size); assertEquals(0, fm.buffered)
    }
    @Test fun anAnnouncedHugeFrameBuffersAtMost65537Bytes() {
        val fm = DnsTcpFramer(); val b = byteArrayOf(0xFF.toByte(), 0xFF.toByte()) + ByteArray(40000)
        assertTrue(fm.feed(b, 0, b.size).isEmpty()); assertTrue(fm.buffered <= 65537)
    }
    @Test fun randomChunkingGivesTheSameMessages() {
        val rnd = java.util.Random(3)
        repeat(300) {
            val ms = (0 until 1 + rnd.nextInt(6)).map { q(rnd.nextInt(65536), 1 + rnd.nextInt(70), "l${rnd.nextInt(1000)}", "com") + ByteArray(rnd.nextInt(40)) }
            val all = ms.fold(ByteArray(0)) { a, m -> a + fr(m) }
            val fm = DnsTcpFramer(); val got = ArrayList<ByteArray>(); var p = 0
            while (p < all.size) { val n = 1 + rnd.nextInt(30); val e = minOf(all.size, p + n); got += fm.feed(all, p, e - p); p = e }
            assertEquals(ms.size, got.size); ms.forEachIndexed { i, m -> assertArrayEquals(m, got[i]) }
        }
    }
    @Test fun randomBytesNeverThrowAndStayBounded() {
        val rnd = java.util.Random(5)
        repeat(2000) { val fm = DnsTcpFramer(); repeat(5) { val b = ByteArray(rnd.nextInt(300)); rnd.nextBytes(b); fm.feed(b, 0, b.size); assertTrue(fm.buffered <= 65537) } }
    }

    @Test fun servfailKeepsIdAndQuestionAndZeroesTheCounts() {
        val query = q(0xABCD, 1, "www", "example", "com") + byteArrayOf(0, 0, 0x29, 0x10, 0, 0, 0, 0, 0, 0, 0)
        val r = DnsUtil.servfail(query)!!
        assertEquals(0xABCD, DnsUtil.u16(r, 0)); assertEquals(0x8182, DnsUtil.u16(r, 2)); assertEquals(1, DnsUtil.u16(r, 4))
        for (k in 6..11) assertEquals(0, r[k].toInt())
        assertEquals(12 + name("www", "example", "com").size + 4, r.size)
        assertTrue("it is a reply to that query", DnsUtil.isReplyTo(query, r))
    }
    @Test fun servfailForAQueryWithABrokenQuestionHasNoQuestion() {
        val query = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 5, 1, 2)
        val r = DnsUtil.servfail(query)!!
        assertEquals(12, r.size); assertEquals(0, DnsUtil.u16(r, 4)); assertEquals(0x8182, DnsUtil.u16(r, 2)); assertEquals(0x1234, DnsUtil.u16(r, 0))
    }
    @Test fun servfailNeedsAHeader() { assertNull(DnsUtil.servfail(ByteArray(11))); assertNull(DnsUtil.servfail(ByteArray(0))) }
    @Test fun servfailNeverThrows() { val rnd = java.util.Random(11); repeat(3000) { val b = ByteArray(rnd.nextInt(80)); rnd.nextBytes(b); DnsUtil.servfail(b) } }
}
