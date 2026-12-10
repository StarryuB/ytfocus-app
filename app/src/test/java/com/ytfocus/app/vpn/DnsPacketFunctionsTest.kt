package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behavior tests for functions no test names: DnsUtil.isServerFailure, sameTxid, skipName and PacketBuild.ipChecksum.
 * skipName is local to DnsUtil.aRecords: it is reached through the names that aRecords has to walk. SYNTHETIC data. NOT COMPILED, NOT RUN.
 */
class DnsPacketFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun reply(flagsHi: Int, flagsLo: Int, n: Int = 12) = ByteArray(n).also { it[2] = flagsHi.toByte(); it[3] = flagsLo.toByte() }

    // ---------------- isServerFailure ----------------
    @Test fun isServerFailure_onlyServfailAndRefusedCount() {
        for (rc in 0..15) assertEquals("rcode $rc", rc == 2 || rc == 5, DnsUtil.isServerFailure(reply(0x81, 0x80 or rc)))
    }

    @Test fun isServerFailure_theFlagBitsAroundTheRcodeAreIgnored() {
        assertTrue(DnsUtil.isServerFailure(reply(0x81, 0x82)))
        assertTrue(DnsUtil.isServerFailure(reply(0x00, 0x02)))
        assertTrue(DnsUtil.isServerFailure(reply(0xFF, 0xF5)))
        assertFalse("rcode 0 with every other bit set", DnsUtil.isServerFailure(reply(0xFF, 0xF0)))
        assertFalse("the rcode is in byte 3, not byte 2", DnsUtil.isServerFailure(reply(0x02, 0x80)))
    }

    @Test fun isServerFailure_needsAtLeastFourBytes() {
        assertFalse(DnsUtil.isServerFailure(ByteArray(0)))
        assertFalse(DnsUtil.isServerFailure(b(0, 0, 0x81)))
        assertTrue(DnsUtil.isServerFailure(b(0, 0, 0x81, 0x82)))
    }

    // ---------------- sameTxid ----------------
    private val q = b(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0)
    private fun r(id0: Int, id1: Int, n: Int = 12) = ByteArray(n).also { it[0] = id0.toByte(); it[1] = id1.toByte() }

    @Test fun sameTxid_bothIdBytesMustMatch() {
        assertTrue(DnsUtil.sameTxid(q, r(0x12, 0x34)))
        assertFalse(DnsUtil.sameTxid(q, r(0x13, 0x34)))
        assertFalse(DnsUtil.sameTxid(q, r(0x12, 0x35)))
    }

    @Test fun sameTxid_aReplyShorterThanAHeaderIsNeverTheirs() {
        assertFalse(DnsUtil.sameTxid(q, r(0x12, 0x34, 11)))
        assertTrue(DnsUtil.sameTxid(q, r(0x12, 0x34, 12)))
        assertFalse("len says 11 of a 40 byte buffer", DnsUtil.sameTxid(q, r(0x12, 0x34, 40), 11))
        assertTrue("len says 12 of a 40 byte buffer", DnsUtil.sameTxid(q, r(0x12, 0x34, 40), 12))
    }

    @Test fun sameTxid_aQueryWithoutAnIdMatchesNothing() {
        assertFalse(DnsUtil.sameTxid(b(0x12), r(0x12, 0x34)))
        assertFalse(DnsUtil.sameTxid(ByteArray(0), r(0, 0)))
    }

    // ---------------- skipName (through aRecords) ----------------
    private fun u16(v: Int) = b(v shr 8, v and 0xFF)
    private fun u32(v: Long) = b(((v shr 24) and 0xFF).toInt(), ((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt(), (v and 0xFF).toInt())
    private fun name(vararg labels: String) = labels.fold(ByteArray(0)) { a, l -> a + b(l.length) + l.toByteArray(Charsets.US_ASCII) } + b(0)
    private fun header(qd: Int, an: Int) = b(0xAB, 0xCD, 0x81, 0x80) + u16(qd) + u16(an) + b(0, 0, 0, 0)
    private fun question(nm: ByteArray) = nm + u16(1) + u16(1)
    private fun a(nm: ByteArray, ip: Int, ttl: Long = 60, type: Int = 1, cls: Int = 1, rd: ByteArray = u32(ip.toLong() and 0xFFFFFFFFL)) = nm + u16(type) + u16(cls) + u32(ttl) + u16(rd.size) + rd
    private val ptr = b(0xC0, 0x0C)
    private val ip1 = 0x01020304

    @Test fun skipName_aCompressionPointerIsTwoBytes() {
        val r = header(1, 1) + question(name("www", "example", "com")) + a(ptr, ip1, 77)
        assertEquals(listOf(ip1 to 77L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_aNameWrittenOutInFullIsWalkedLabelByLabel() {
        val r = header(1, 1) + question(name("a", "bc")) + a(name("www", "example", "com"), ip1, 5)
        assertEquals(listOf(ip1 to 5L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_aLabelsThenPointerNameEndsAtThePointer() {
        val r = header(1, 1) + question(name("x")) + a(b(3, 'w'.code, 'w'.code, 'w'.code, 0xC0, 0x0C), ip1, 9)
        assertEquals(listOf(ip1 to 9L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_theRootNameIsOneByte() {
        val r = header(1, 1) + question(name("x")) + a(b(0), ip1, 3)
        assertEquals(listOf(ip1 to 3L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_everyQuestionIsSkippedWithItsTypeAndClass() {
        val r = header(2, 1) + question(name("a", "b")) + question(name("cc")) + a(ptr, ip1, 4)
        assertEquals(listOf(ip1 to 4L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_walksPastRecordsThatAreNotAddressesToTheNextOne() {
        val ip2 = 0x0A0B0C0D
        val r = header(1, 3) + question(name("h")) +
            a(ptr, 0, 10, type = 28, rd = ByteArray(16)) +
            a(name("o", "k"), ip2, 11) +
            a(ptr, ip1, 12, cls = 3)
        assertEquals(listOf(ip2 to 11L), DnsUtil.aRecords(r))
    }

    @Test fun skipName_theLabelWalkStopsAfter128Steps() {
        fun many(n: Int) = ByteArray(0).let { var x = it; repeat(n) { x += b(1, 'a'.code) }; x + b(0) }
        val ok = header(1, 1) + question(many(127)) + a(ptr, ip1, 2)
        assertEquals("127 labels and the end byte is the last name that fits", listOf(ip1 to 2L), DnsUtil.aRecords(ok))
        val bad = header(1, 1) + question(many(128)) + a(ptr, ip1, 2)
        assertEquals("one more label is refused as a whole", emptyList<Pair<Int, Long>>(), DnsUtil.aRecords(bad))
    }

    @Test fun skipName_aNameThatRunsOffTheEndKeepsWhatWasReadSoFar() {
        val r = header(1, 2) + question(name("h")) + a(ptr, ip1, 6) + b(5, 'a'.code, 'b'.code)
        assertEquals(listOf(ip1 to 6L), DnsUtil.aRecords(r))
    }

    // ---------------- ipChecksum ----------------
    private fun sum(x: ByteArray, off: Int = 0, len: Int = x.size) = PacketBuild.ipChecksum(x, off, len)

    @Test fun ipChecksum_matchesTheRfc1071Example() {
        assertEquals(0x220D, sum(b(0x00, 0x01, 0xF2, 0x03, 0xF4, 0xF5, 0xF6, 0xF7)))
    }

    @Test fun ipChecksum_matchesAKnownIpv4Header() {
        val h = b(0x45, 0x00, 0x00, 0x73, 0x00, 0x00, 0x40, 0x00, 0x40, 0x11, 0x00, 0x00, 0xC0, 0xA8, 0x00, 0x01, 0xC0, 0xA8, 0x00, 0xC7)
        assertEquals(0xB861, sum(h))
        h[10] = 0xB8.toByte(); h[11] = 0x61
        assertEquals("a header that carries its own checksum sums to zero", 0, sum(h))
    }

    @Test fun ipChecksum_anOddLastByteIsTheHighHalfOfAWord() {
        assertEquals(0xFEFF, sum(b(0x01)))
        assertEquals(0xFEFF, sum(b(0xFF, 0xFF, 0x01)))
        assertEquals(0xFFFF - 0x0201 - 0x0300, sum(b(0x02, 0x01, 0x03)))
    }

    @Test fun ipChecksum_carriesFoldBackIn() {
        assertEquals(0, sum(b(0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF)))
        assertEquals("0x1FFFF folds to 0x10000, which folds again to 1", 0xFFFE, sum(b(0xFF, 0xFF, 0xFF, 0xFF, 0x00, 0x01)))
        assertEquals(0xFFFF, sum(ByteArray(0)))
        assertEquals("200 words of 0xFFFF need more than one fold", 0, sum(ByteArray(400) { 0xFF.toByte() }))
    }

    @Test fun ipChecksum_bytesAreUnsignedAndOnlyTheRangeCounts() {
        assertEquals(0xFFFF - 0x80FF, sum(b(0x80, 0xFF)))
        val padded = b(0xEE, 0xEE, 0xEE) + b(0x00, 0x01, 0xF2, 0x03, 0xF4, 0xF5, 0xF6, 0xF7) + b(0xDD, 0xDD)
        assertEquals(0x220D, sum(padded, 3, 8))
        assertEquals("an odd range inside a longer array", 0xFEFF, sum(b(0xEE, 0x01, 0x55), 1, 1))
    }
}
