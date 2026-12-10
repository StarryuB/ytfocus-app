package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/* Tun-side packets not covered by TcpBridge fuzz: UDP that is not DNS, ICMP, IPv6 extension headers, IPv4 options/TTL=0/bad checksums,
   TCP flag soup, and the packets we write back. SYNTHETIC. Seeded: 3000 cases (FuzzSize: FUZZ_CASES env for big runs), seed 20261207 (-Dytf.fuzz.cases / -Dytf.fuzz.seed). RED first, NOT run. */
class PacketBuildFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    /* independent reference: ones-complement sum of 16-bit words, 1 means valid when the checksum field is included */
    private fun fold(b: ByteArray, off: Int, len: Int, extra: Long = 0): Int {
        var s = extra
        var i = off
        val end = off + len
        while (i + 1 < end) { s += ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF); i += 2 }
        if (i < end) s += (b[i].toInt() and 0xFF) shl 8
        while (s ushr 16 != 0L) s = (s and 0xFFFF) + (s ushr 16)
        return s.toInt()
    }
    private fun rip(r: Random): ByteArray { val a = ByteArray(4); r.nextBytes(a); return a }

    @Test fun udpAnswerPacketsAreWellFormed() {
        val r = Random(seed); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val pl = ByteArray(if (r.nextInt(50) == 0) 0 else r.nextInt(1473)); r.nextBytes(pl)
            val s = rip(r); val d = rip(r); val sp = r.nextInt(65536); val dp = r.nextInt(65536)
            val p = PacketBuild.buildUdpPacket(s, d, sp, dp, pl)
            fun f(m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i len=${pl.size} $m") }
            if (p.size != 28 + pl.size) f("size ${p.size}")
            val ip = PacketGuard.parse(p, p.size)
            if (ip == null || ip.ihl != 20 || ip.total != p.size || ip.proto != 17) { f("own packet rejected by PacketGuard.parse"); continue }
            val up = PacketGuard.udpPayload(p, ip)
            if (up == null || up.first != 28 || up.second != pl.size || !p.copyOfRange(28, p.size).contentEquals(pl)) f("udpPayload mismatch")
            if (fold(p, 0, 20) != 0xFFFF) f("IP header checksum invalid")
            val pseudo = fold(p, 12, 8) .toLong() + 17 + (8 + pl.size)
            if (fold(p, 20, 8 + pl.size, pseudo) != 0xFFFF) f("UDP checksum invalid")
            if (p[26].toInt() == 0 && p[27].toInt() == 0) f("UDP checksum is zero")
            if (((p[20].toInt() and 0xFF) shl 8 or (p[21].toInt() and 0xFF)) != sp || ((p[22].toInt() and 0xFF) shl 8 or (p[23].toInt() and 0xFF)) != dp) f("ports")
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("UDP builder broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun icmpUnreachableForAnyAcceptedPacket() {
        val r = Random(seed + 1); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val ihl = 20 + 4 * r.nextInt(11)
            val n = ihl + r.nextInt(if (r.nextInt(10) == 0) 3000 else 40)
            val orig = ByteArray(n + r.nextInt(5)); r.nextBytes(orig); orig[0] = (0x40 or (ihl / 4)).toByte()
            val p = try { PacketBuild.buildIcmpUnreachable(orig, ihl, n) } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i ihl=$ihl n=$n threw ${e.javaClass.simpleName}"); continue }
            fun f(m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i ihl=$ihl n=$n $m") }
            val quote = ihl + minOf(8, n - ihl)
            if (p.size != 28 + quote) f("size ${p.size}")
            if (p.size > 28 + 60 + 8) f("reply bigger than IP header + 8 bytes + 60")
            if (fold(p, 0, 20) != 0xFFFF) f("IP header checksum invalid")
            if (fold(p, 20, p.size - 20) != 0xFFFF) f("ICMP checksum invalid")
            if (p[9].toInt() != 1 || p[20].toInt() != 3 || p[21].toInt() != 3) f("not ICMP 3/3")
            if (!p.copyOfRange(12, 16).contentEquals(orig.copyOfRange(16, 20)) || !p.copyOfRange(16, 20).contentEquals(orig.copyOfRange(12, 16))) f("addresses not swapped")
            if (!p.copyOfRange(28, p.size).contentEquals(orig.copyOfRange(0, quote))) f("quote differs")
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("ICMP builder broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun noIcmpErrorForMulticastBroadcastLoopbackOrNonUnicastSource() {
        fun pk(src: List<Int>, dst: List<Int>) = ByteArray(40).also { it[0] = 0x45; for (k in 0..3) { it[12 + k] = src[k].toByte(); it[16 + k] = dst[k].toByte() } }
        val ok = listOf(10, 0, 0, 2) to listOf(93, 184, 216, 34)
        assertTrue(PacketGuard.icmpAllowed(pk(ok.first, ok.second)))
        for (d in listOf(listOf(224, 0, 0, 251), listOf(239, 255, 255, 250), listOf(255, 255, 255, 255), listOf(0, 0, 0, 0), listOf(127, 0, 0, 1), listOf(240, 0, 0, 1)))
            assertFalse("ICMP error to dst $d", PacketGuard.icmpAllowed(pk(ok.first, d)))
        for (s in listOf(listOf(224, 0, 0, 1), listOf(255, 255, 255, 255), listOf(0, 0, 0, 0), listOf(127, 0, 0, 1)))
            assertFalse("ICMP error to src $s", PacketGuard.icmpAllowed(pk(s, ok.second)))
    }

    @Test fun ipv4HeaderMutationsNeverBreakTheGuard() {
        val r = Random(seed + 2); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val ihl = 20 + 4 * r.nextInt(11)
            val payload = r.nextInt(80)
            val total = ihl + payload
            val p = ByteArray(total + r.nextInt(3)); r.nextBytes(p)
            p[0] = (0x40 or (ihl / 4)).toByte()
            p[2] = (total shr 8).toByte(); p[3] = total.toByte()
            p[6] = 0x40; p[7] = 0                                  // DF only
            if (r.nextInt(3) == 0) p[8] = 0                        // TTL 0
            p[9] = intArrayOf(1, 6, 17, 2, 41, 47, 50, 58, 132, 255, r.nextInt(256))[r.nextInt(11)].toByte()
            if (r.nextInt(2) == 0) { p[10] = r.nextInt(256).toByte(); p[11] = r.nextInt(256).toByte() }   // wrong checksum
            if (r.nextInt(4) == 0) p[0] = (r.nextInt(256)).toByte()
            if (r.nextInt(6) == 0) { p[6] = r.nextInt(256).toByte(); p[7] = r.nextInt(256).toByte() }
            val n = if (r.nextInt(5) == 0) r.nextInt(p.size + 1) else p.size
            val ip = try { PacketGuard.parse(p, n) } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i parse threw ${e.javaClass.simpleName}"); continue }
            if (ip == null) continue
            fun f(m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i ihl=${ip.ihl} total=${ip.total} n=$n proto=${ip.proto} $m") }
            if (ip.ihl < 20 || ip.ihl > ip.total || ip.total > n || ip.ihl % 4 != 0) f("inconsistent Ip")
            if (((p[6].toInt() and 0xFF) shl 8 or (p[7].toInt() and 0xFF)) and 0x3FFF != 0) f("fragment accepted")
            if (ip.proto == 17) {
                val up = try { PacketGuard.udpPayload(p, ip) } catch (e: Throwable) { f("udpPayload threw ${e.javaClass.simpleName}"); null }
                if (up != null && (up.first < ip.ihl + 8 || up.second < 0 || up.first + up.second > ip.total)) f("udp payload out of bounds ${up.first},${up.second}")
            }
            if (ip.proto == 6) {
                val seg = ip.total - ip.ihl
                val ok = try { PacketGuard.tcpOk(p, ip.ihl, seg, n - ip.ihl) } catch (e: Throwable) { f("tcpOk threw ${e.javaClass.simpleName}"); false }
                if (ok) { val doff = ((p[ip.ihl + 12].toInt() and 0xF0) shr 4) * 4; if (doff < 20 || doff > seg) f("tcpOk accepted data offset $doff for segment $seg") }
            }
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("PacketGuard IPv4 invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun ipv6AndExtensionHeadersAlwaysDropped() {
        val r = Random(seed + 3)
        for (i in 0 until cases) {
            val p = ByteArray(40 + r.nextInt(200)); r.nextBytes(p)
            p[0] = (0x60 or r.nextInt(16)).toByte()
            p[6] = intArrayOf(0, 43, 44, 50, 51, 60, 17, 6, 58, 59, 135, r.nextInt(256))[r.nextInt(12)].toByte()
            assertNull("seed=$seed case=$i IPv6 packet accepted", PacketGuard.parse(p, p.size))
        }
    }

    @Test fun everyTcpFlagByteAndDataOffsetIsBoundsSafe() {
        for (flags in 0..255) for (doff in 0..15) for (seg in intArrayOf(0, 19, 20, 21, 24, 40, 60, 61)) {
            val p = ByteArray(20 + 64); p[20 + 12] = (doff shl 4).toByte(); p[20 + 13] = flags.toByte()
            val ok = PacketGuard.tcpOk(p, 20, seg, seg)
            if (ok) assertTrue("flags=$flags doff=$doff seg=$seg", doff * 4 in 20..seg)
        }
    }
}
