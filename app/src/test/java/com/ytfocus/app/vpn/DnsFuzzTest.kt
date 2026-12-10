package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/fuzz-net. DNS packet parser fuzz. SYNTHETIC packets built here. Written, NOT yet run (gradle paused).
 * By reading DnsUtil: no crash path found (aRecords catches everything; questionEnd/qname bound their loops). What the
 * tests pin: no exception for any bytes, loops end on pointer cycles, and two disagreements between the parsers:
 * qname() lets one label carry a dot (so "youtube.com" as ONE label is classed as the YouTube name by YtIpSet),
 * and questionEnd() accepts a name without terminator after 128 labels where qname() would not.
 */
class DnsFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun hdr(id: Int = 0x1234, flags: Int = 0x0100, qd: Int = 1, an: Int = 0) =
        byteArrayOf((id shr 8).toByte(), id.toByte(), (flags shr 8).toByte(), flags.toByte(), 0, qd.toByte(), 0, an.toByte(), 0, 0, 0, 0)
    private fun name(vararg labels: String): ByteArray {
        var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(); return o + byteArrayOf(0)
    }
    private fun q(type: Int, vararg labels: String) = hdr() + name(*labels) + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    private fun aRec(ip: Int, ttl: Long = 60, ptr: Boolean = true) =
        (if (ptr) byteArrayOf(0xC0.toByte(), 12) else name("x")) + byteArrayOf(0, 1, 0, 1, (ttl shr 24).toByte(), (ttl shr 16).toByte(), (ttl shr 8).toByte(), ttl.toByte(), 0, 4,
            (ip shr 24).toByte(), (ip shr 16).toByte(), (ip shr 8).toByte(), ip.toByte())

    @Test fun normalQuery() {
        val x = q(1, "www", "youtube", "com")
        assertEquals("www.youtube.com", DnsUtil.qname(x)); assertEquals(x.size, DnsUtil.questionEnd(x))
    }
    @Test fun selfPointerInQuestionTerminates() {
        val x = hdr() + byteArrayOf(0xC0.toByte(), 12, 0, 65, 0, 1)   // pointer to itself
        DnsUtil.qname(x); DnsUtil.questionEnd(x); DnsUtil.nodataFor(x)
    }
    @Test fun pointerCycleInAnswersTerminates() {
        val r = hdr(flags = 0x8180, an = 2) + name("a") + byteArrayOf(0, 1, 0, 1) +
            byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4) + byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 5, 6, 7, 8)
        assertEquals(2, DnsUtil.aRecords(r).size)
    }
    @Test fun answerCountLargerThanDataIsBounded() {
        val r = hdr(flags = 0x8180, qd = 1, an = 255) + name("a") + byteArrayOf(0, 1, 0, 1) + aRec(0x01020304)
        assertEquals(1, DnsUtil.aRecords(r).size)
    }
    @Test fun questionCountHugeIsBounded() {
        val r = hdr(qd = 0xFF, an = 0) + name("a") + byteArrayOf(0, 1, 0, 1)
        r[4] = 0xFF.toByte(); r[5] = 0xFF.toByte()
        assertEquals(0, DnsUtil.aRecords(r).size)
    }
    @Test fun ttlUsesAll32Bits() {
        val r = hdr(flags = 0x8180, an = 1) + name("a") + byteArrayOf(0, 1, 0, 1) + aRec(0x01020304, 0xFFFFFFFFL)
        assertEquals(0xFFFFFFFFL, DnsUtil.aRecords(r)[0].second)
    }
    @Test fun labelClaimingMoreThanThePacketHas() {
        val x = hdr() + byteArrayOf(63) + "abc".toByteArray()
        assertEquals(-1, DnsUtil.questionEnd(x)); assertNull(DnsUtil.qname(x)); assertNull(DnsUtil.nodataFor(x))
    }
    @Test fun truncationAtEveryLength() {
        val full = hdr(flags = 0x8180, an = 1) + name("www", "youtube", "com") + byteArrayOf(0, 65, 0, 1) + aRec(0x01020304)
        for (n in 0..full.size) { val t = full.copyOf(n); DnsUtil.qname(t); DnsUtil.questionEnd(t); DnsUtil.nodataFor(t); DnsUtil.aRecords(t) }
    }
    @Test fun nodataKeepsTheQuestionAndZeroesTheCounts() {
        val x = q(65, "www", "youtube", "com") + byteArrayOf(0, 0, 0x29, 0x10, 0, 0, 0, 0, 0, 0, 0)   // trailing EDNS OPT
        val r = DnsUtil.nodataFor(x)!!
        assertEquals(DnsUtil.questionEnd(x), r.size)
        assertEquals(0x81, r[2].toInt() and 0xFF); assertEquals(0x80, r[3].toInt() and 0xFF)
        for (k in 6..11) assertEquals(0, r[k].toInt())
        assertEquals(x[0], r[0]); assertEquals(x[1], r[1])
    }
    @Test fun randomBytesNeverThrow() {
        val rnd = Random(53)
        repeat(30000) {
            val x = ByteArray(rnd.nextInt(120)).also { rnd.nextBytes(it) }
            /* test-reliability5: oracle, not only "does not throw": same input gives the same answer twice, a no-data reply is never longer than the query, records are bounded */
            assertEquals(DnsUtil.qname(x), DnsUtil.qname(x)); assertEquals(DnsUtil.questionEnd(x), DnsUtil.questionEnd(x))
            val nd = DnsUtil.nodataFor(x); val nd2 = DnsUtil.nodataFor(x)
            assertTrue("nodataFor is not deterministic", (nd == null && nd2 == null) || (nd != null && nd2 != null && nd.contentEquals(nd2)))
            if (nd != null) assertTrue("no-data reply ${nd.size} B for a ${x.size} B query", nd.size <= x.size)
            val ar = DnsUtil.aRecords(x); assertEquals(ar, DnsUtil.aRecords(x)); assertTrue(ar.size <= 64)
        }
    }
    @Test fun mutatedRepliesNeverThrowAndRecordsStayBounded() {
        val base = hdr(flags = 0x8180, an = 2) + name("www", "youtube", "com") + byteArrayOf(0, 1, 0, 1) + aRec(0x01020304) + aRec(0x05060708)
        val rnd = Random(54)
        repeat(30000) {
            val m = base.copyOf(); repeat(1 + rnd.nextInt(5)) { m[rnd.nextInt(m.size)] = rnd.nextInt(256).toByte() }
            assertTrue(DnsUtil.aRecords(m).size <= 64); DnsUtil.nodataFor(m); DnsUtil.qname(m)
        }
    }
    @Test fun nodataIsNeverAnswerForAResponsePacket() {
        val x = q(65, "www", "youtube", "com"); x[2] = 0x81.toByte()   // QR=1: a reply, not a query
        assertNull("a reply must not be answered with another reply", DnsUtil.nodataFor(x))
    }
    @Test fun nonStandardOpcodeIsNotAnswered() {
        val x = q(65, "www", "youtube", "com"); x[2] = 0x28   // opcode 5 (UPDATE)
        assertNull(DnsUtil.nodataFor(x))
    }
    @Test fun dotInsideALabelIsNotTreatedAsASeparator() {
        val x = hdr() + byteArrayOf(11) + "youtube.com".toByteArray() + byteArrayOf(0, 0, 1, 0, 1)
        assertNull("one label 'youtube.com' is not the YouTube name", DnsUtil.qname(x))
    }
    @Test fun nameOver255ThroughManyLabelsIsRejectedByBothParsers() {
        var n = ByteArray(0); repeat(130) { n += byteArrayOf(1, 'a'.code.toByte()) }
        val x = hdr() + n + byteArrayOf(0, 65, 0, 1, 0, 0, 0, 0)
        assertNull(DnsUtil.qname(x)); assertEquals(-1, DnsUtil.questionEnd(x))
    }
    @Test fun nameOver255BytesIsRejected() {
        val labels = Array(5) { "a".repeat(63) }
        assertNull(DnsUtil.qname(q(1, *labels)))
    }
}
