package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/vpn-udp-flow-oracle. SYNTHETIC, pure JVM, seeded. Written from reading the code at 3a630067 (z8), NOT run.
 * Reference models for UdpNat (LRU, per-source cap, idle sweep, open-failure memo, no leaked or double-closed flow),
 * PacketGuard.parse/udpPayload (fragments, bad lengths), UdpPolicy.classify, and the checksums and lengths of the
 * packets PacketBuild writes back. Expected: every test PASSES (no hole found).
 */
class VpnUdpFlowOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* ---------- UdpNat against a reference model ---------- */

    private class Fl(val id: Int)
    private class M(val key: UdpNat.Key, val id: Int, var last: Long)

    @Test fun natAgreesWithAReferenceModelAndNeverLeaksOrDoubleClosesAFlow() {
        for (seed in 1..60) {
            val rnd = Random(seed.toLong())
            val maxFlows = 4 + rnd.nextInt(30); val idle = 1000L + rnd.nextInt(3000); val perSrc = 2 + rnd.nextInt(8); val backoff = 500L
            fun fails(k: UdpNat.Key) = k.dstPort % 5 == 0
            var nextId = 0; val created = ArrayList<Int>(); val closed = ArrayList<Int>()
            val nat = UdpNat<Fl>(maxFlows, idle, { k -> if (fails(k)) null else Fl(nextId++).also { created.add(it.id) } }, { closed.add(it.id) }, perSrc, backoff, 256)
            val model = ArrayList<M>(); val failedM = HashMap<UdpNat.Key, Long>(); val closedM = ArrayList<Int>(); var modelId = 0
            fun find(k: UdpNat.Key) = model.firstOrNull { it.key == k }
            var t = 10_000L
            repeat(1500) { step ->
                t += rnd.nextInt(400)
                val k = UdpNat.Key(1 + rnd.nextInt(6), 1 + rnd.nextInt(5), 1 + rnd.nextInt(12))
                val r = rnd.nextInt(100)
                val tag = "seed $seed step $step"
                if (r < 62) {
                    val got = nat.get(k, t)?.id
                    val m = find(k)
                    val want: Int? = if (m != null) { m.last = t; model.remove(m); model.add(m); m.id } else {
                        val f = failedM[k]
                        if (f != null && t >= f && t - f < backoff) null
                        else if (fails(k)) { failedM[k] = t; null }
                        else {
                            val id = modelId++; failedM.remove(k); model.add(M(k, id, t))
                            while (model.count { it.key.srcPort == k.srcPort } > perSrc) { val v = model.first { it.key.srcPort == k.srcPort && it.key != k }; model.remove(v); closedM.add(v.id) }
                            while (model.size > maxFlows) { val v = model.first { it.key != k }; model.remove(v); closedM.add(v.id) }
                            id
                        }
                    }
                    assertEquals("$tag get $k", want, got)
                } else if (r < 77) {
                    nat.touch(k, t); find(k)?.let { it.last = t; model.remove(it); model.add(it) }
                } else if (r < 89) {
                    val n = nat.sweep(t); val gone = model.filter { t - it.last >= idle }
                    model.removeAll(gone); gone.forEach { closedM.add(it.id) }
                    assertEquals("$tag sweep count", gone.size, n)
                } else if (r < 99) {
                    nat.remove(k); find(k)?.let { model.remove(it); closedM.add(it.id) }
                } else {
                    nat.closeAll(); model.forEach { closedM.add(it.id) }; model.clear()
                }
                assertEquals("$tag size", model.size, nat.size)
                assertTrue("$tag never over the cap", nat.size <= maxFlows)
                assertEquals("$tag closed set", closedM.sorted(), closed.sorted())
                assertEquals("$tag a flow was closed twice", closed.size, closed.toSet().size)
            }
            nat.closeAll()
            assertEquals("seed $seed: every flow that was opened is closed in the end", created.sorted(), closed.sorted())
        }
    }

    /* ---------- IPv4 guard: fragments, lengths ---------- */

    private fun pkt(ihlWords: Int, total: Int, fragField: Int, proto: Int, size: Int, udpLen: Int = -1): ByteArray {
        val p = ByteArray(size)
        if (size > 0) p[0] = (0x40 or ihlWords).toByte()
        if (size > 3) { p[2] = (total shr 8).toByte(); p[3] = total.toByte() }
        if (size > 7) { p[6] = (fragField shr 8).toByte(); p[7] = fragField.toByte() }
        if (size > 9) p[9] = proto.toByte()
        val ihl = ihlWords * 4
        if (udpLen >= 0 && size > ihl + 5) { p[ihl + 4] = (udpLen shr 8).toByte(); p[ihl + 5] = udpLen.toByte() }
        return p
    }

    @Test fun fragmentsAndInconsistentLengthsAreDroppedEverythingElseParses() {
        assertNotNull(PacketGuard.parse(pkt(5, 36, 0, 17, 36), 36))
        assertNotNull("DF alone is fine", PacketGuard.parse(pkt(5, 36, 0x4000, 17, 36), 36))
        assertNull("MF set, offset 0 (the first fragment)", PacketGuard.parse(pkt(5, 36, 0x2000, 17, 36), 36))
        assertNull("offset 1, MF clear (the last fragment)", PacketGuard.parse(pkt(5, 36, 0x0001, 17, 36), 36))
        assertNull("offset and DF", PacketGuard.parse(pkt(5, 36, 0x4000 or 0x1FFF, 17, 36), 36))
        assertNotNull("the reserved bit alone is not a fragment", PacketGuard.parse(pkt(5, 36, 0x8000, 17, 36), 36))
        assertNull("total longer than what was read", PacketGuard.parse(pkt(5, 40, 0, 17, 36), 36))
        assertNull("total below the header", PacketGuard.parse(pkt(5, 19, 0, 17, 36), 36))
        assertNull("ihl 4 words", PacketGuard.parse(pkt(4, 36, 0, 17, 36), 36))
        assertNull("ihl beyond the read bytes", PacketGuard.parse(pkt(15, 36, 0, 17, 36), 36))
        assertNull("fewer than 20 bytes", PacketGuard.parse(pkt(5, 19, 0, 17, 19), 19))
        assertNull("n beyond the buffer", PacketGuard.parse(pkt(5, 36, 0, 17, 36), 37))
        assertNull("version 6 is not parse()'s", PacketGuard.parse(pkt(5, 36, 0, 17, 36).also { it[0] = 0x65 }, 36))
        val ok = PacketGuard.parse(pkt(5, 30, 0, 17, 64), 64)!!   /* padding after the total is ignored */
        assertEquals(30, ok.total)
        val ip = PacketGuard.parse(pkt(5, 36, 0, 17, 36, udpLen = 16), 36)!!
        assertEquals((28) to 8, PacketGuard.udpPayload(pkt(5, 36, 0, 17, 36, udpLen = 16), ip))
        assertNull("UDP length 7", PacketGuard.udpPayload(pkt(5, 36, 0, 17, 36, udpLen = 7), ip))
        assertNull("UDP length past the IP total", PacketGuard.udpPayload(pkt(5, 36, 0, 17, 36, udpLen = 17), ip))
        assertEquals("UDP length 8 is an empty datagram", 28 to 0, PacketGuard.udpPayload(pkt(5, 36, 0, 17, 36, udpLen = 8), ip))
        val short = PacketGuard.parse(pkt(5, 24, 0, 17, 24), 24)!!
        assertNull("IP total without room for a UDP header", PacketGuard.udpPayload(pkt(5, 24, 0, 17, 24), short))
    }

    @Test fun parseAndUdpPayloadAgreeWithAReferenceOnRandomPackets() {
        val rnd = Random(0xF4A6)
        repeat(20000) { i ->
            val size = rnd.nextInt(100)
            val p = ByteArray(size).also { rnd.nextBytes(it) }
            if (size >= 12 && rnd.nextInt(10) < 7) {
                p[0] = (0x40 or (5 + rnd.nextInt(4))).toByte()
                val tot = maxOf(0, size - rnd.nextInt(3) + rnd.nextInt(3)); p[2] = (tot shr 8).toByte(); p[3] = tot.toByte()
                val fr = intArrayOf(0, 0, 0x4000, 0x2000, 0x0007, 0x6000, 0x8000)[rnd.nextInt(7)]; p[6] = (fr shr 8).toByte(); p[7] = fr.toByte()
            }
            val n = if (rnd.nextInt(8) == 0) size + rnd.nextInt(4) else size
            val got = PacketGuard.parse(p, n)
            var want: Triple<Int, Int, Int>? = null
            if (n >= 20 && n <= p.size && ((p[0].toInt() shr 4) and 0xF) == 4) {
                val ihl = (p[0].toInt() and 0xF) * 4
                val total = ((p[2].toInt() and 0xFF) shl 8) or (p[3].toInt() and 0xFF)
                val frag = ((p[6].toInt() and 0xFF) shl 8) or (p[7].toInt() and 0xFF)
                if (ihl in 20..n && total >= ihl && total <= n && (frag and 0x3FFF) == 0) want = Triple(ihl, total, p[9].toInt() and 0xFF)
            }
            assertEquals("case $i", want, got?.let { Triple(it.ihl, it.total, it.proto) })
            if (got != null) {
                val up = PacketGuard.udpPayload(p, got)
                var wu: Pair<Int, Int>? = null
                if (got.total >= got.ihl + 8) {
                    val ul = ((p[got.ihl + 4].toInt() and 0xFF) shl 8) or (p[got.ihl + 5].toInt() and 0xFF)
                    if (ul >= 8 && got.ihl + ul <= got.total) wu = (got.ihl + 8) to (ul - 8)
                }
                assertEquals("case $i udp", wu, up)
            }
        }
    }

    /* ---------- IPv6: no walking, no throw ---------- */

    @Test fun ipv6WithExtensionHeadersOrFragmentHeaderGetsNoIcmpAndNothingThrows() {
        fun v6(next: Int, payload: Int, size: Int = 40 + payload): ByteArray {
            val p = ByteArray(size); p[0] = 0x60; p[4] = (payload shr 8).toByte(); p[5] = payload.toByte(); p[6] = next.toByte(); p[7] = 64
            p[8] = 0x20; p[9] = 1; p[23] = 5; p[24] = 0x20; p[25] = 1; if (size > 39) p[39] = 9
            return p
        }
        for (next in listOf(6, 17)) { val p = v6(next, 20); assertTrue(PacketGuard.icmp6Allowed(p, PacketGuard.parse6(p, p.size)!!.total)) }
        for (next in listOf(0, 43, 44, 50, 51, 58, 60, 135, 255)) {   /* hop-by-hop, routing, FRAGMENT, ESP, AH, ICMPv6, dest options, mobility: never answered */
            val p = v6(next, 24); assertNotNull(PacketGuard.parse6(p, p.size)); assertFalse("next $next", PacketGuard.icmp6Allowed(p, p.size))
        }
        assertNull("payload length longer than what was read", PacketGuard.parse6(v6(17, 100, 60), 60))
        assertNull("fewer than 40 bytes", PacketGuard.parse6(v6(17, 0, 39), 39))
        val rnd = Random(77)
        repeat(5000) {
            val p = ByteArray(rnd.nextInt(120)).also { rnd.nextBytes(it) }; if (p.isNotEmpty() && rnd.nextBoolean()) p[0] = 0x60
            try { val ip = PacketGuard.parse6(p, p.size); if (ip != null) { PacketGuard.icmp6Allowed(p, ip.total); assertTrue(ip.total <= p.size); PacketBuild.buildIcmp6Unreachable(p, ip.total, 4) } }
            catch (e: AssertionError) { throw e } catch (e: Throwable) { fail("threw ${e.javaClass.simpleName} for ${p.size} bytes") }
        }
    }

    /* ---------- UdpPolicy.classify against the rules ---------- */

    @Test fun classifyFollowsTheRules() {
        val now = 1_000L; val yt = YtIpSet()
        val ytIps = listOf(0x01020304, 0x08080808); val others = listOf(0x0A0A0A0A, 0x0B0B0B0B)
        ytIps.forEach { yt.learn(it, 0L) }; others.forEach { yt.learnOther(it, 0L) }
        val rnd = Random(9)
        val pool = ytIps + others + listOf(0, 0x7F000001, 0xE0000001.toInt(), 0xFFFFFFFF.toInt(), 0x0C0C0C0C, 0xC0A80101.toInt(), 0x0A00000A)
        repeat(3000) { i ->
            val ip = pool[rnd.nextInt(pool.size)]; val port = intArrayOf(53, 443, 443, 80, 5353, 1900, 3478, 0, 65535)[rnd.nextInt(9)]
            val first = (ip ushr 24) and 0xFF
            val want = when {
                port == 53 -> UdpAction.DNS
                first == 0 || first == 127 || first >= 224 -> UdpAction.ICMP_UNREACHABLE
                ip in ytIps -> UdpAction.ICMP_UNREACHABLE
                port == 443 && ip !in others -> UdpAction.ICMP_UNREACHABLE
                else -> UdpAction.FORWARD
            }
            assertEquals("case $i ip=${ip.toString(16)} port=$port", want, UdpPolicy.classify(ip, port, yt, now))
        }
        for (ip in others + 0x0C0C0C0C) assertEquals("non-443 UDP to anything but YouTube and the reserved ranges is forwarded untouched", UdpAction.FORWARD, UdpPolicy.classify(ip, 3478, yt, now))
    }

    /* ---------- what is written back: lengths and checksums ---------- */

    private fun fold(b: ByteArray, off: Int, len: Int, extra: Long): Int {
        var s = extra; var i = 0
        while (i + 1 < len) { s += ((b[off + i].toInt() and 0xFF) shl 8) or (b[off + i + 1].toInt() and 0xFF); i += 2 }
        if (i < len) s += (b[off + i].toInt() and 0xFF) shl 8
        while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
        return s.toInt() and 0xFFFF
    }

    @Test fun udpAndIcmpPacketsWrittenToTheTunHaveRightLengthsAndChecksums() {
        val rnd = Random(0xC5)
        repeat(1500) { i ->
            val src = ByteArray(4).also { rnd.nextBytes(it) }; val dst = ByteArray(4).also { rnd.nextBytes(it) }
            val payload = ByteArray(if (i % 50 == 0) 1472 else rnd.nextInt(300)).also { rnd.nextBytes(it) }
            val sp = 1 + rnd.nextInt(65535); val dp = 1 + rnd.nextInt(65535)
            val u = PacketBuild.buildUdpPacket(src, dst, sp, dp, payload)
            assertEquals(28 + payload.size, u.size); assertEquals(u.size, DnsUtil.u16(u, 2)); assertEquals(0xFFFF, fold(u, 0, 20, 0))
            assertEquals(8 + payload.size, DnsUtil.u16(u, 24)); assertEquals(sp, DnsUtil.u16(u, 20)); assertEquals(dp, DnsUtil.u16(u, 22))
            val pseudo = (((src[0].toInt() and 0xFF) shl 8) or (src[1].toInt() and 0xFF)) + (((src[2].toInt() and 0xFF) shl 8) or (src[3].toInt() and 0xFF)) +
                (((dst[0].toInt() and 0xFF) shl 8) or (dst[1].toInt() and 0xFF)) + (((dst[2].toInt() and 0xFF) shl 8) or (dst[3].toInt() and 0xFF)) + 17 + (8 + payload.size)
            assertEquals("case $i udp checksum", 0xFFFF, fold(u, 20, 8 + payload.size, pseudo.toLong()))
            assertTrue("a zero UDP checksum is never written", DnsUtil.u16(u, 26) != 0)
            assertArrayEquals(payload, u.copyOfRange(28, u.size))

            val ihl = 20 + 4 * rnd.nextInt(11); val n = ihl + 8 + rnd.nextInt(40)
            val orig = ByteArray(n).also { rnd.nextBytes(it) }; orig[0] = (0x40 or (ihl / 4)).toByte()
            val ic = PacketBuild.buildIcmpUnreachable(orig, ihl, n)
            val quote = ihl + 8
            assertEquals(20 + 8 + quote, ic.size); assertEquals(ic.size, DnsUtil.u16(ic, 2)); assertEquals(0xFFFF, fold(ic, 0, 20, 0))
            assertEquals(1, ic[9].toInt()); assertEquals(3, ic[20].toInt()); assertEquals(3, ic[21].toInt())
            assertEquals("case $i icmp checksum", 0xFFFF, fold(ic, 20, ic.size - 20, 0))
            assertArrayEquals(orig.copyOfRange(16, 20), ic.copyOfRange(12, 16)); assertArrayEquals(orig.copyOfRange(12, 16), ic.copyOfRange(16, 20))
            assertArrayEquals(orig.copyOfRange(0, quote), ic.copyOfRange(28, ic.size))
        }
    }

    @Test fun icmpV6ChecksumAndSizeAreRight() {
        val rnd = Random(0x66)
        repeat(300) { i ->
            val n = 40 + rnd.nextInt(1500); val orig = ByteArray(n).also { rnd.nextBytes(it) }; orig[0] = 0x60
            val r = PacketBuild.buildIcmp6Unreachable(orig, n, 4)
            assertTrue("case $i size ${r.size}", r.size <= 1280)
            assertEquals(r.size - 40, DnsUtil.u16(r, 4)); assertEquals(58, r[6].toInt())
            val pseudo = fold(r, 8, 32, 0).toLong() + (r.size - 40) + 58   /* addresses + upper-layer length + next header */
            assertEquals("case $i icmpv6 checksum", 0xFFFF, fold(r, 40, r.size - 40, pseudo))
            assertArrayEquals(orig.copyOfRange(24, 40), r.copyOfRange(8, 24)); assertArrayEquals(orig.copyOfRange(8, 24), r.copyOfRange(24, 40))
        }
    }

    /* ---------- ICMP limiter ---------- */

    @Test fun icmpLimiterGrantsOnePerGapAndStaysBounded() {
        val lim = IcmpLimiter(200, 512); val rnd = Random(3); var t = 0L; val lastGrant = HashMap<UdpNat.Key, Long>()
        repeat(5000) { i ->
            t += rnd.nextInt(120); val k = UdpNat.Key(1 + rnd.nextInt(200), 1, 443)
            val prev = lastGrant[k]
            val g = lim.allow(k, t)
            assertEquals("case $i", prev == null || t - prev >= 200, g)
            if (g) lastGrant[k] = t
        }
        val flood = IcmpLimiter(200, 512)
        for (i in 0 until 5000) flood.allow(UdpNat.Key(i, i, i), 1000L)
        assertTrue("table bound ${flood.size}", flood.size <= 512)
    }
}
