package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Random

/* IPv6 sink: the tun carries IPv6 so a browser cannot bypass the filter over v6, and answers v6 TCP/UDP with ICMPv6 destination unreachable
   so Happy Eyeballs falls back to IPv4 at once. SYNTHETIC. Seeded, 3000 cases (FuzzSize: FUZZ_CASES env for big runs) (-Dytf.fuzz.seed/-Dytf.fuzz.cases). RED first, NOT run, NOT verified on a device. */
class Ipv6SinkTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    @Test fun dualStackNetworkGetsV6AddressAndDefaultV6Route() {
        assertTrue(VpnPlan.routes(true).contains("0.0.0.0" to 0))
        assertTrue("no ::/0 route: IPv6 of the browser bypasses the tun", VpnPlan.routes(true).contains("::" to 0))
        val v6 = VpnPlan.addresses(true).filter { it.first.contains(':') }
        assertEquals(1, v6.size)
        val a = InetAddress.getByName(v6[0].first)
        assertTrue(a is Inet6Address)
        assertEquals("ULA fc00::/7", 0xFC, a.address[0].toInt() and 0xFE)
        assertEquals(128, v6[0].second)
        assertTrue(VpnPlan.addresses(true).contains("10.10.0.2" to 32))
    }

    @Test fun ipv6OnlyNetworkKeepsTheOldPlanNoV6() {
        assertEquals(listOf("10.10.0.2" to 32), VpnPlan.addresses(false))
        assertEquals(listOf("0.0.0.0" to 0), VpnPlan.routes(false))
    }

    @Test fun hasUsableV4NeedsARealAddressAndADefaultRoute() {
        assertTrue(VpnPlan.hasUsableV4(listOf("192.168.1.20"), true))
        assertTrue(VpnPlan.hasUsableV4(listOf("100.64.3.9"), true))      // CGNAT is real v4
        assertFalse("no default v4 route", VpnPlan.hasUsableV4(listOf("192.168.1.20"), false))
        assertFalse(VpnPlan.hasUsableV4(emptyList(), true))
        assertFalse("link-local 169.254/16 is not connectivity", VpnPlan.hasUsableV4(listOf("169.254.10.2"), true))
        assertFalse("loopback / 0.0.0.0", VpnPlan.hasUsableV4(listOf("127.0.0.1", "0.0.0.0"), true))
        assertFalse("not an address", VpnPlan.hasUsableV4(listOf("", "fe80::1", "abc"), true))
        assertTrue(VpnPlan.hasUsableV4(listOf("169.254.1.1", "10.0.0.5"), true))
    }

    @Test fun rebuildOnlyWhenDualStackChanged() {
        assertFalse(VpnPlan.needsRebuild(true, true)); assertFalse(VpnPlan.needsRebuild(false, false))
        assertTrue(VpnPlan.needsRebuild(false, true)); assertTrue(VpnPlan.needsRebuild(true, false))
    }

    /* independent reference: pseudo-header = src, dst, 32-bit upper-layer length, 3 zero bytes, next header 58 */
    private fun refValid(p: ByteArray): Boolean {
        val len = p.size - 40
        val bb = java.io.ByteArrayOutputStream()
        bb.write(p, 8, 32)
        bb.write(byteArrayOf((len ushr 24).toByte(), (len ushr 16).toByte(), (len ushr 8).toByte(), len.toByte(), 0, 0, 0, 58))
        bb.write(p, 40, len)
        val b = bb.toByteArray()
        var s = 0L; var i = 0
        while (i + 1 < b.size) { s += ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF); i += 2 }
        if (i < b.size) s += (b[i].toInt() and 0xFF) shl 8
        while (s ushr 16 != 0L) s = (s and 0xFFFF) + (s ushr 16)
        return s == 0xFFFFL
    }
    private fun v6(r: Random, n: Int, next: Int): ByteArray {
        val p = ByteArray(n); r.nextBytes(p)
        p[0] = 0x60.toByte(); p[1] = (r.nextInt(16)).toByte()
        val pl = n - 40
        p[4] = (pl shr 8).toByte(); p[5] = pl.toByte(); p[6] = next.toByte(); p[7] = (1 + r.nextInt(255)).toByte()
        p[8] = 0x20; p[24] = 0x20          // unicast src and dst
        return p
    }

    @Test fun icmp6UnreachableIsWellFormedForAnyPacket() {
        val r = Random(seed); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val n = 40 + r.nextInt(if (r.nextInt(10) == 0) 3000 else 120)
            val orig = v6(r, n, if (r.nextBoolean()) 6 else 17)
            val code = if (r.nextBoolean()) 4 else 0
            val p = try { PacketBuild.buildIcmp6Unreachable(orig, n, code) } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i n=$n threw ${e.javaClass.simpleName}"); continue }
            fun f(m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i n=$n code=$code $m") }
            val quote = minOf(n, 1280 - 48)
            if (p.size != 48 + quote) f("size ${p.size}")
            if (p.size > 1280) f("reply over the IPv6 minimum MTU")
            if ((p[0].toInt() and 0xF0) != 0x60) f("version")
            if ((((p[4].toInt() and 0xFF) shl 8) or (p[5].toInt() and 0xFF)) != p.size - 40) f("payload length field")
            if (p[6].toInt() != 58) f("next header")
            if (p[7].toInt() and 0xFF < 2) f("hop limit")
            if (!p.copyOfRange(8, 24).contentEquals(orig.copyOfRange(24, 40)) || !p.copyOfRange(24, 40).contentEquals(orig.copyOfRange(8, 24))) f("addresses not swapped")
            if (p[40].toInt() != 1 || (p[41].toInt() and 0xFF) != code) f("type/code")
            if (p[44].toInt() != 0 || p[45].toInt() != 0 || p[46].toInt() != 0 || p[47].toInt() != 0) f("unused field not zero")
            if (!p.copyOfRange(48, p.size).contentEquals(orig.copyOfRange(0, quote))) f("quote differs")
            if (!refValid(p)) f("ICMPv6 checksum invalid (pseudo-header)")
        }
        assertTrue("ICMPv6 builder broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    private fun addr(first: Int, last: Int = 1): ByteArray = ByteArray(16).also { it[0] = first.toByte(); it[15] = last.toByte() }
    private fun pk(src: ByteArray, dst: ByteArray, next: Int): ByteArray = ByteArray(60).also { it[0] = 0x60; it[5] = 20; it[6] = next.toByte(); it[7] = 64; System.arraycopy(src, 0, it, 8, 16); System.arraycopy(dst, 0, it, 24, 16) }

    @Test fun icmp6OnlyForUnicastTcpOrUdp() {
        val u = addr(0x20); val u2 = addr(0x26, 7)
        assertTrue(PacketGuard.icmp6Allowed(pk(u, u2, 6), 60))
        assertTrue(PacketGuard.icmp6Allowed(pk(u, u2, 17), 60))
        assertTrue("link-local unicast is fine", PacketGuard.icmp6Allowed(pk(addr(0xFE, 2), addr(0xFE, 3), 17), 60))
        assertFalse("router solicitation / MLD go to multicast", PacketGuard.icmp6Allowed(pk(u, addr(0xFF, 2), 58), 60))
        assertFalse(PacketGuard.icmp6Allowed(pk(u, addr(0xFF, 0x16), 17), 60))
        assertFalse("multicast source", PacketGuard.icmp6Allowed(pk(addr(0xFF, 1), u2, 17), 60))
        assertFalse("unspecified source", PacketGuard.icmp6Allowed(pk(ByteArray(16), u2, 17), 60))
        assertFalse("loopback dst", PacketGuard.icmp6Allowed(pk(u, ByteArray(16).also { it[15] = 1 }, 17), 60))
        assertFalse("unspecified dst", PacketGuard.icmp6Allowed(pk(u, ByteArray(16), 17), 60))
        for (nh in listOf(0, 43, 44, 50, 51, 58, 59, 60, 135, 255)) assertFalse("next header $nh", PacketGuard.icmp6Allowed(pk(u, u2, nh), 60))
        assertFalse("shorter than an IPv6 header", PacketGuard.icmp6Allowed(ByteArray(39), 39))
    }

    @Test fun parse6NeverThrowsAndBoundsHold() {
        val r = Random(seed + 1); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val p = ByteArray(r.nextInt(200)); r.nextBytes(p)
            if (p.isNotEmpty() && r.nextInt(3) > 0) p[0] = (0x60 or r.nextInt(16)).toByte()
            if (p.size > 5 && r.nextInt(2) == 0) { val pl = r.nextInt(p.size + 1); p[4] = (pl shr 8).toByte(); p[5] = pl.toByte() }
            val n = if (r.nextInt(4) == 0) r.nextInt(p.size + 1) else p.size
            val ip = try { PacketGuard.parse6(p, n) } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i threw ${e.javaClass.simpleName}"); continue }
            if (ip != null) {
                if (p.isEmpty() || (p[0].toInt() and 0xF0) != 0x60) fails.add("seed=$seed case=$i accepted a non-v6 packet")
                if (ip.total < 40 || ip.total > n) fails.add("seed=$seed case=$i total=${ip.total} n=$n")
            }
        }
        val v4 = ByteArray(60); v4[0] = 0x45
        assertNull(PacketGuard.parse6(v4, 60))
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun limiterNeverGrantsMoreThanBurstPlusRate() {
        val r = Random(seed + 2)
        for (round in 0 until 200) {
            val cap = 1 + r.nextInt(50); val rate = 1 + r.nextInt(300)
            val b = TokenBucket(cap, rate)
            var t = 1_000_000L; val t0 = t; var granted = 0
            for (k in 0 until 500) {
                t += r.nextInt(30).toLong(); if (r.nextInt(50) == 0) t -= r.nextInt(100).toLong()   // clock may step back
                if (b.tryTake(t)) granted++
            }
            val maxElapsed = (t - t0) + 100 * 10
            assertTrue("round=$round granted=$granted cap=$cap rate=$rate", granted <= cap + rate * (maxElapsed / 1000.0) + 1)
        }
        val b = TokenBucket(5, 10)
        repeat(5) { assertTrue(b.tryTake(0)) }
        assertFalse(b.tryTake(0))
        assertTrue("one token is back after 100 ms at 10/s", b.tryTake(150))
    }
}
