package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/* lane/tun-packet-fuzz. Differential fuzz of PacketGuard against a reference written here from the RFC field layouts (not copied from the code): for every generated packet the
   accept/drop decision AND the returned offsets must equal the reference, and nothing throws. Inputs: random bytes, and valid IPv4/UDP/TCP/IPv6 packets with one field mutated
   (IHL below 5 or above the packet, total length short/long, fragment bits, UDP length 0/short/long, TCP data offset 0..15, `n` above the buffer, IPv6 payload length and
   next-header chains). SYNTHETIC, no sockets, no threads. Fixed seed (-Dytf.fuzz.seed), cases from FuzzSize (default 3000 per test). NOT COMPILED, NOT RUN: a red is a product bug
   or a wrong oracle, read the message. */
class PacketGuardDiffFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun put16(b: ByteArray, o: Int, v: Int) { if (o + 1 < b.size) { b[o] = (v shr 8).toByte(); b[o + 1] = v.toByte() } }

    /** A mostly valid IPv4 packet (proto 17/6/1) of 20..80 payload bytes, then mutated in 0..3 places. */
    private fun v4(r: Random): ByteArray {
        val proto = intArrayOf(17, 6, 1, 47)[r.nextInt(4)]
        val ihl = 20 + 4 * r.nextInt(3)
        val body = 20 + r.nextInt(50)
        val p = ByteArray(ihl + body); r.nextBytes(p)
        p[0] = (0x40 or (ihl / 4)).toByte(); put16(p, 2, p.size); put16(p, 6, 0x4000); p[9] = proto.toByte()
        if (proto == 17) put16(p, ihl + 4, body)
        if (proto == 6) p[ihl + 12] = ((5 + r.nextInt(3)) shl 4).toByte()
        repeat(r.nextInt(4)) {
            when (r.nextInt(8)) {
                0 -> p[0] = ((p[0].toInt() and 0xF0) or r.nextInt(16)).toByte()            // IHL 0..15
                1 -> p[0] = ((r.nextInt(16) shl 4) or (p[0].toInt() and 0x0F)).toByte()    // version
                2 -> put16(p, 2, r.nextInt(0x10000))                                        // total length
                3 -> put16(p, 6, r.nextInt(0x10000))                                        // flags + fragment offset
                4 -> if (p.size > 24) put16(p, 20 + r.nextInt(p.size - 21), r.nextInt(0x10000))
                5 -> p[9] = r.nextInt(256).toByte()
                6 -> if (p.size > ihl + 12) p[ihl + 12] = r.nextInt(256).toByte()           // TCP data offset byte
                else -> p[12 + r.nextInt(8)] = r.nextInt(256).toByte()                      // addresses
            }
        }
        return p
    }

    private fun v6(r: Random): ByteArray {
        val p = ByteArray(40 + r.nextInt(80)); r.nextBytes(p)
        p[0] = (0x60 or (p[0].toInt() and 0x0F)).toByte()
        put16(p, 4, p.size - 40)
        p[6] = intArrayOf(6, 17, 0, 43, 44, 60, 58, 59, 255)[r.nextInt(9)].toByte()
        repeat(r.nextInt(3)) {
            when (r.nextInt(5)) {
                0 -> p[0] = r.nextInt(256).toByte()
                1 -> put16(p, 4, r.nextInt(0x10000))
                2 -> p[6] = r.nextInt(256).toByte()
                3 -> p[8] = 0xFF.toByte()                                                   // multicast source
                else -> { for (k in 24 until 39) p[k] = 0; p[39] = r.nextInt(3).toByte() }   // :: / ::1 / ::2 destination
            }
        }
        return p
    }

    private fun pick(r: Random): ByteArray = if (r.nextInt(6) == 0) ByteArray(r.nextInt(100)).also { r.nextBytes(it) } else v4(r)

    private fun refParse(p: ByteArray, n: Int): IntArray? {
        if (n < 20 || n > p.size) return null
        if ((p[0].toInt() and 0xFF) ushr 4 != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (ihl < 20 || ihl > n) return null
        val total = u16(p, 2)
        if (total < ihl || total > n) return null
        if ((u16(p, 6) and 0x3FFF) != 0) return null
        return intArrayOf(ihl, total, p[9].toInt() and 0xFF)
    }

    @Test fun ipv4ParseMatchesTheReference() {
        val r = Random(seed)
        repeat(cases) { i ->
            val p = pick(r)
            val n = when (r.nextInt(4)) { 0 -> r.nextInt(p.size + 5); 1 -> p.size; 2 -> maxOf(0, p.size - r.nextInt(4)); else -> p.size + r.nextInt(3) }
            val want = refParse(p, n)
            val got = PacketGuard.parse(p, n)
            if (want == null) assertNull("case $i n=$n size=${p.size}: must drop", got)
            else {
                assertNotNull("case $i n=$n size=${p.size}: must accept ihl=${want[0]} total=${want[1]}", got)
                assertEquals("case $i ihl", want[0], got!!.ihl); assertEquals("case $i total", want[1], got.total); assertEquals("case $i proto", want[2], got.proto)
            }
        }
    }

    @Test fun udpPayloadMatchesTheReferenceAndStaysInsideThePacket() {
        val r = Random(seed + 1)
        var accepted = 0
        repeat(cases) { i ->
            val p = v4(r)
            val ip = PacketGuard.parse(p, p.size) ?: return@repeat
            if (ip.proto != 17) return@repeat
            val got = PacketGuard.udpPayload(p, ip)
            val want: Pair<Int, Int>? = if (ip.total < ip.ihl + 8) null else {
                val len = u16(p, ip.ihl + 4)
                if (len < 8 || ip.ihl + len > ip.total) null else (ip.ihl + 8) to (len - 8)
            }
            assertEquals("case $i ihl=${ip.ihl} total=${ip.total}", want, got)
            if (got != null) { accepted++; assertTrue("case $i payload outside the packet", got.first >= 0 && got.second >= 0 && got.first + got.second <= ip.total) }
        }
        assertTrue("the generator must reach the accepted branch ($accepted)", accepted > cases / 20)
    }

    @Test fun tcpHeaderCheckMatchesTheReference() {
        val r = Random(seed + 2)
        var accepted = 0
        repeat(cases) { i ->
            val p = v4(r)
            val ip = PacketGuard.parse(p, p.size) ?: return@repeat
            if (ip.proto != 6) return@repeat
            val off = ip.ihl
            val seg = ip.total - ip.ihl
            val avail = if (r.nextInt(4) == 0) r.nextInt(seg + 3) else seg
            val got = PacketGuard.tcpOk(p, off, seg, avail)
            val want = seg >= 20 && off + seg <= p.size && avail >= seg && ((p[off + 12].toInt() and 0xF0) ushr 4) * 4 in 20..seg
            assertEquals("case $i off=$off seg=$seg avail=$avail dataOff=${(p[minOf(off + 12, p.size - 1)].toInt() and 0xF0) ushr 4}", want, got)
            if (got) accepted++
        }
        assertTrue("the generator must reach the accepted branch ($accepted)", accepted > cases / 20)
    }

    @Test fun icmpV4DecisionMatchesTheReference() {
        val r = Random(seed + 3)
        repeat(cases) { i ->
            val p = pick(r)
            if (r.nextInt(3) == 0 && p.size >= 20) { p[12] = intArrayOf(0, 10, 127, 223, 224, 255)[r.nextInt(6)].toByte(); p[16] = intArrayOf(0, 10, 127, 223, 224, 255)[r.nextInt(6)].toByte() }
            fun uni(o: Int): Boolean { val f = p[o].toInt() and 0xFF; return f != 0 && f != 127 && f < 224 }
            val want = p.size >= 20 && uni(12) && uni(16)
            assertEquals("case $i size=${p.size}", want, PacketGuard.icmpAllowed(p))
        }
    }

    @Test fun ipv6ParseAndIcmpDecisionMatchTheReference() {
        val r = Random(seed + 4)
        repeat(cases) { i ->
            val p = if (r.nextInt(6) == 0) ByteArray(r.nextInt(60)).also { r.nextBytes(it) } else v6(r)
            val n = when (r.nextInt(3)) { 0 -> r.nextInt(p.size + 4); 1 -> p.size; else -> maxOf(0, p.size - r.nextInt(3)) }
            val wantParse: IntArray? =
                if (n < 40 || n > p.size || (p[0].toInt() and 0xF0) != 0x60 || 40 + u16(p, 4) > n) null else intArrayOf(40 + u16(p, 4), p[6].toInt() and 0xFF)
            val got = PacketGuard.parse6(p, n)
            if (wantParse == null) assertNull("case $i n=$n size=${p.size}: must drop", got)
            else { assertNotNull("case $i: must accept", got); assertEquals("case $i total", wantParse[0], got!!.total); assertEquals("case $i next", wantParse[1], got.next) }

            if (n >= 40 && p.size >= 40 && n <= p.size) {
                fun uni(off: Int): Boolean {
                    if ((p[off].toInt() and 0xFF) == 0xFF) return false
                    val head0 = (0 until 15).all { p[off + it].toInt() == 0 }
                    return !(head0 && (p[off + 15].toInt() and 0xFF) <= 1)
                }
                val next = p[6].toInt() and 0xFF
                val want = (next == 6 || next == 17) && uni(8) && uni(24)
                assertEquals("case $i next=$next", want, PacketGuard.icmp6Allowed(p, n))
            }
        }
    }

    @Test fun anIpv6ExtensionHeaderChainIsNeverAnsweredNorWalked() {
        val r = Random(seed + 5)
        repeat(cases) { i ->
            val p = ByteArray(40 + 8 * (1 + r.nextInt(30))); r.nextBytes(p)
            p[0] = 0x60.toByte(); put16(p, 4, p.size - 40)
            p[6] = intArrayOf(0, 43, 44, 60, 51, 50)[r.nextInt(6)].toByte()            // hop-by-hop, routing, fragment, destination, AH, ESP
            for (k in 40 until p.size step 8) p[k] = intArrayOf(0, 43, 44, 60, 6, 17)[r.nextInt(6)].toByte()   // chained next headers
            p[8] = 0x20; p[24] = 0x20                                                   // unicast both ways
            assertFalse("case $i: an extension header is dropped silently", PacketGuard.icmp6Allowed(p, p.size))
            assertNotNull("case $i: the header itself is well formed", PacketGuard.parse6(p, p.size))
        }
    }
}
