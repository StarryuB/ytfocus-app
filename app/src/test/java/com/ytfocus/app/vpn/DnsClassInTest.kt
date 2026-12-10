package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/dns-class-in. RED on 093c07e1 / f576700d: DnsUtil.aRecords reads type 1 + length 4 without looking at the class,
 * so a CH (3) or ANY (255) "A" record is learned as an address. Only class IN (1) is an Internet address.
 * Product edge case (a real resolver never sends one), not a live failure. Written from reading, NOT run.
 */
class DnsClassInTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun w16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun enc(vararg labels: String): ByteArray { var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(); return o + byteArrayOf(0) }
    private fun rec(cls: Int, ip: Int) = byteArrayOf(0xC0.toByte(), 12) + w16(1) + w16(cls) + byteArrayOf(0, 0, 0, 60) + w16(4) +
        byteArrayOf((ip shr 24).toByte(), (ip shr 16).toByte(), (ip shr 8).toByte(), ip.toByte())
    private fun query(vararg labels: String) = w16(1) + w16(0x0100) + w16(1) + w16(0) + w16(0) + w16(0) + enc(*labels) + w16(1) + w16(1)
    private fun reply(q: ByteArray, recs: List<ByteArray>): ByteArray {
        var r = q.copyOf(); r[2] = 0x81.toByte(); r[3] = 0x80.toByte(); r[7] = recs.size.toByte()
        for (x in recs) r += x
        return r
    }

    @Test fun onlyClassInRecordsAreAddresses() {
        val q = query("www", "example", "com")
        val r = reply(q, listOf(rec(1, 0x01020304), rec(3, 0x05060708), rec(255, 0x090A0B0C), rec(0x8001, 0x0D0E0F10), rec(1, 0x11121314)))
        assertEquals(listOf(0x01020304, 0x11121314), DnsUtil.aRecords(r).map { it.first })
    }

    @Test fun aClassChaRecordIsNotLearnedForAYouTubeName() {
        val q = query("www", "youtube", "com"); val now = 1_000_000L
        val y = YtIpSet(); y.learnFromDns(q, reply(q, listOf(rec(1, 0x01020304), rec(3, 0x05060708))), now)
        assertTrue(y.contains(0x01020304, now)); assertFalse(y.contains(0x05060708, now)); assertEquals(1, y.size)
        val o = query("www", "example", "com"); val y2 = YtIpSet(); y2.learnFromDns(o, reply(o, listOf(rec(3, 0x0A0A0A0A))), now)
        assertFalse("a non-IN record is not a known address for QUIC either", y2.knownOther(0x0A0A0A0A, now))
    }
}
