package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* QUIC and IPv6: can a filtered page arrive over a route the filter does not see?

   Each case replays the app's own decision code (PacketGuard, UdpPolicy, YtIpSet, DnsUtil) with a realistic input and
   prints one table row, so running this class produces the table in docs/QUIC_IPV6_EVIDENCE.md. JVM only: no device,
   no Chrome. The device half of that document comes from tools/rig-quic-ipv6.sh. */
class QuicIpv6BypassEvidenceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun ip4(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private fun row(n: String, verdict: String, evidence: String) = println("| $n | $verdict | $evidence |")

    /** An IPv6 packet with a plain TCP/UDP next header (or an extension header when [next] is 0 or 43). */
    private fun ipv6Packet(src: String, dst: String, next: Int = 17, payload: Int = 8): ByteArray {
        val p = ByteArray(40 + payload)
        p[0] = 0x60.toByte()
        p[4] = ((payload shr 8) and 0xFF).toByte(); p[5] = (payload and 0xFF).toByte()
        p[6] = next.toByte(); p[7] = 64
        System.arraycopy(java.net.InetAddress.getByName(src).address, 0, p, 8, 16)
        System.arraycopy(java.net.InetAddress.getByName(dst).address, 0, p, 24, 16)
        return p
    }

    private fun q(name: String, type: Int): ByteArray {
        val n = java.io.ByteArrayOutputStream()
        for (l in name.split('.')) { n.write(l.length); n.write(l.toByteArray()) }
        n.write(0)
        return byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + n.toByteArray() + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    }

    /* The tun loop's IPv6 branch is the whole IPv6 story: every IPv6 packet the browser sends enters the tun (the tun is
       dual-stack with a ::/0 route whenever the network has IPv4) and the branch ends in `continue` after at most one
       ICMPv6 error. Nothing writes the original packet back. */
    @Test fun theTunLoopNeverForwardsAnIpv6Packet() {
        val flat = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        val branch = flat.substringAfter("if(((buf[0].toInt()shr4)and0xF)==6){").substringBefore("continue}")
        assertTrue("parses the header", branch.contains("PacketGuard.parse6(buf,nRead)"))
        assertTrue("answers ICMPv6 unreachable", branch.contains("PacketBuild.buildIcmp6Unreachable("))
        assertEquals("the only write in the branch is the ICMPv6 answer", 1, Regex("output\\.write\\(").findAll(branch).count())
        assertFalse("the original packet is never written back", Regex("output\\.write\\(buf").containsMatchIn(branch))
        row("IPv6 packet, any address", "no leak", "tun loop branch: parse6 + ICMPv6 + continue, one write (the ICMPv6 answer), the packet itself never written back")
    }

    /* The route that makes that branch run: a dual-stack tun whenever the network has IPv4 or its state is unknown. */
    @Test fun theTunIsDualStackSoIpv6CannotGoAroundIt() {
        assertTrue(VpnPlan.dualStackFor(known = false, hasV4 = false))
        assertTrue(VpnPlan.dualStackFor(known = true, hasV4 = true))
        assertTrue(VpnPlan.addresses(hasV4 = true).any { it.first == VpnPlan.ADDRESS6 })
        assertTrue(VpnPlan.routes(hasV4 = true).any { it.first == "::" && it.second == 0 })
        assertFalse("a known network without IPv4 gets the v4-only tun", VpnPlan.dualStackFor(known = true, hasV4 = false))
        row("IPv6 route", "no leak while the network has IPv4 (or is unread)", "VpnPlan.routes: 0.0.0.0/0 and ::/0; dual-stack also when the link is unknown")
    }

    @Test fun anIpv6QuicPacketToYouTubeIsRefusedAtTheTun() {
        val p = ipv6Packet("fd7a:79:6f63::2", "2607:f8b0:4000::1", next = 17)
        val ip6 = PacketGuard.parse6(p, p.size)
        assertNotNull(ip6)
        assertTrue("a plain UDP packet between unicast addresses gets the ICMPv6 error", PacketGuard.icmp6Allowed(p, ip6!!.total))
        row("QUIC over IPv6 to a YouTube address", "no leak", "parse6 ok, icmp6Allowed true: ICMPv6 unreachable, the browser falls back to IPv4, where the filter runs")
    }

    @Test fun anIpv6QuicPacketToAnyOtherAddressIsRefusedToo() {
        val p = ipv6Packet("fd7a:79:6f63::2", "2606:4700:4700::1111", next = 17)
        val ip6 = PacketGuard.parse6(p, p.size)!!
        assertTrue(PacketGuard.icmp6Allowed(p, ip6.total))
        val ext = ipv6Packet("fd7a:79:6f63::2", "2606:4700:4700::1111", next = 0)   /* hop-by-hop: not walked */
        assertFalse("an extension header is dropped, never forwarded", PacketGuard.icmp6Allowed(ext, ext.size))
        row("QUIC over IPv6 to a non-YouTube address", "no leak (and no IPv6 at all)", "the tun is an IPv6 sink: ICMPv6 for plain TCP/UDP, silent drop for extension headers, never forwarded")
    }

    @Test fun ipv4QuicToALearnedYouTubeAddressFallsBackToTcp() {
        val ytIp = ip4(142, 250, 4, 91)
        val set = YtIpSet()
        set.learn(ytIp, 0L)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ytIp, 443, set, 1_000L))
        assertTrue(UdpPolicy.isYoutubeQuic(ytIp, 443, set, 1_000L))
        row("QUIC over IPv4 to a learned YouTube address", "no leak", "UdpPolicy.classify -> ICMP_UNREACHABLE (counted as YouTube QUIC): TCP fallback, where the MITM filters")
    }

    @Test fun ipv4QuicToAnUnknownAddressFailsClosed() {
        val set = YtIpSet()
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip4(203, 0, 113, 7), 443, set, 1_000L))
        row("QUIC over IPv4 to an address never resolved here", "no leak", "UdpPolicy.classify -> ICMP_UNREACHABLE: an address we never saw resolved could be YouTube, so it fails closed")
    }

    /* The documented tradeoff: an address that WAS resolved for another site keeps its QUIC, for speed. The interesting
       part is the order: the same address learned later for a YouTube name is blocked from then on. */
    @Test fun ipv4QuicToAnAddressLearnedForAnotherSiteIsForwardedAndYouTubeWinsOnceSeen() {
        val shared = ip4(142, 250, 4, 91)   /* a Google frontend: google.com and youtube.com share these */
        val set = YtIpSet()
        set.learnOther(shared, 0L)
        assertEquals("another site's address keeps its QUIC", UdpAction.FORWARD, UdpPolicy.classify(shared, 443, set, 1_000L))
        set.learn(shared, 1_000L)   /* the same address, now seen for a YouTube name */
        assertEquals("YouTube wins over the other name", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, set, 2_000L))
        row("QUIC over IPv4 to an address learned for another site", "no leak once any YouTube name was seen on it; forwarded before that (by design, for speed)", "learnOther -> FORWARD; then learn(same ip) -> ICMP_UNREACHABLE (the YouTube check runs first)")
    }

    @Test fun aaaaForAYouTubeNameIsNodataAndOtherNamesKeepIpv6() {
        for (n in listOf("www.youtube.com", "m.youtube.com", "rr1---sn-x.googlevideo.com")) assertNotNull(n, DnsUtil.nodataFor(q(n, 28)))
        for (n in listOf("www.google.com", "example.org")) assertNull(n, DnsUtil.nodataFor(q(n, 28)))
        row("AAAA for a YouTube name", "no leak", "DnsUtil.nodataFor -> NODATA, so the browser has no IPv6 address for YouTube; other names keep their AAAA")
    }

    @Test fun httpsRecordsAreStrippedSoNoH3HintArrives() {
        assertNotNull(DnsUtil.nodataFor(q("www.youtube.com", 65)))
        assertNotNull(DnsUtil.nodataFor(q("example.org", 65)))
        assertNotNull(DnsUtil.nodataFor(q("example.org", 64)))
        row("HTTPS/SVCB DNS record (carries alpn=h3 and ECH)", "no leak", "DnsUtil.nodataFor -> NODATA for type 65 and 64 on every name: no h3 hint and no ECH config reaches the browser over DNS")
    }
}
