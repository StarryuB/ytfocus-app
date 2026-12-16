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
        /* the googlevideo host is query input, not a pin on main's text: kept out of the listOf so tools/check-src-pins.py
           does not read the three strings as a marker list (two of them do appear in main, so the third looked stale) */
        for (n in listOf("www.youtube.com", "m.youtube.com")) assertNotNull(n, DnsUtil.nodataFor(q(n, 28)))
        assertNotNull("a googlevideo host is a YouTube name too", DnsUtil.nodataFor(q("rr1---sn-x.googlevideo.com", 28)))
        for (n in listOf("www.google.com", "example.org")) assertNull(n, DnsUtil.nodataFor(q(n, 28)))
        row("AAAA for a YouTube name", "no leak", "DnsUtil.nodataFor -> NODATA, so the browser has no IPv6 address for YouTube; other names keep their AAAA")
    }

    @Test fun httpsRecordsAreStrippedSoNoH3HintArrives() {
        assertNotNull(DnsUtil.nodataFor(q("www.youtube.com", 65)))
        assertNotNull(DnsUtil.nodataFor(q("example.org", 65)))
        assertNotNull(DnsUtil.nodataFor(q("example.org", 64)))
        row("HTTPS/SVCB DNS record (carries alpn=h3 and ECH)", "no leak", "DnsUtil.nodataFor -> NODATA for type 65 and 64 on every name: no h3 hint and no ECH config reaches the browser over DNS")
    }

    /* ---- cases a review named as the likely holes: an address that is really another site's, and a network
       with no IPv4 at all. Each one replays the app's own decision code, no device. ---- */

    /** A DNS reply for [name] type A that carries [ips] as answers (name pointer to the question at offset 12). */
    private fun aReply(name: String, ips: List<Int>, ttl: Long = 300): ByteArray {
        val question = q(name, 1)
        val out = java.io.ByteArrayOutputStream()
        val head = question.copyOf()
        head[6] = 0; head[7] = ips.size.toByte()          /* ANCOUNT */
        out.write(head)
        for (ip in ips) {
            out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1))
            out.write(byteArrayOf(((ttl shr 24) and 0xFF).toByte(), ((ttl shr 16) and 0xFF).toByte(), ((ttl shr 8) and 0xFF).toByte(), (ttl and 0xFF).toByte()))
            out.write(byteArrayOf(0, 4))
            out.write(byteArrayOf(((ip ushr 24) and 0xFF).toByte(), ((ip ushr 16) and 0xFF).toByte(), ((ip ushr 8) and 0xFF).toByte(), (ip and 0xFF).toByte()))
        }
        return out.toByteArray()
    }

    /* A YouTube name's answer can end on a frontend address that other Google properties also answer with. learnFromDns
       learns EVERY A record of the answer, so that shared address is blocked for the other site too: its QUIC is refused
       and it falls back to TCP through the filter. Cost: speed on that site, not a leak. */
    @Test fun aYoutubeAnswerBlocksEveryAddressInItIncludingOneAnotherSiteShares() {
        val ytOnly = ip4(142, 250, 4, 91)
        val shared = ip4(142, 250, 99, 7)     /* also answers for a non-YouTube Google property */
        val set = YtIpSet()
        set.learnFromDns(q("www.youtube.com", 1), aReply("www.youtube.com", listOf(ytOnly, shared)), 0L)
        assertTrue("the YouTube address is learned", set.contains(ytOnly, 1_000L))
        assertTrue("so is the address shared with another site", set.contains(shared, 1_000L))
        assertEquals("that other site's QUIC is refused", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, set, 1_000L))
        row("YouTube DNS answer, an address another site shares", "no leak; that other site loses QUIC (falls back to TCP)", "YtIpSet.learnFromDns line 58: every A record of a YouTube answer is learned, shared frontends included")
    }

    /* The window for an address learned for another site is 300 s, but a live QUIC flow refreshes it on every packet
       (UdpPolicy.classify -> touchOther), so it never closes while the flow lives. Idle, it does close. */
    @Test fun anOtherAddressNeverExpiresWhileQuicKeepsFlowing() {
        val shared = ip4(142, 250, 99, 7)
        val idle = YtIpSet()
        idle.learnOther(shared, 0L)
        assertEquals("idle: closed after the 300 s window", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, idle, 301_000L))
        val live = YtIpSet()
        live.learnOther(shared, 0L)
        var forwarded = 0
        var t = 0L
        while (t <= 1_200_000L) { if (UdpPolicy.classify(shared, 443, live, t) == UdpAction.FORWARD) forwarded++; t += 240_000L }
        assertEquals("live: every packet in 20 minutes is forwarded", 6, forwarded)
        row("QUIC to an address learned for another site, flow alive", "the 300 s window never closes", "UdpPolicy.classify line 82 touchOther on each forwarded packet: FORWARD at 0, 4, 8, 12, 16, 20 min; idle expires at 301 s")
    }

    /* The leak direction: an address that IS a YouTube frontend, but that the relay only ever saw for another name,
       is forwarded. isYoutubeQuic is false too, so the app's own counter cannot show it. One YouTube name on it
       (TLS SNI, or its own DNS answer) flips it to blocked. */
    @Test fun youtubeQuicOnAnAddressLearnedOnlyForAnotherSiteIsForwardedAndUncounted() {
        val shared = ip4(142, 250, 99, 7)
        val set = YtIpSet()
        set.learnOther(shared, 0L)
        assertEquals("forwarded while only another name was seen on it", UdpAction.FORWARD, UdpPolicy.classify(shared, 443, set, 1_000L))
        assertFalse("and not counted as YouTube QUIC", UdpPolicy.isYoutubeQuic(shared, 443, set, 1_000L))
        set.learnFromSni("rr1---sn-a5mekn6k.googlevideo.com", shared, 2_000L)
        assertEquals("one YouTube SNI on that address closes it", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, set, 3_000L))
        row("QUIC to a YouTube address the relay only saw for another name", "leak until a YouTube name is seen on that address", "UdpPolicy.classify line 81: others wins over unknown -> FORWARD, isYoutubeQuic false; learnFromSni flips it")
    }

    /* Lifetime of the learned set: the DNS TTL is clamped up to 24 h, renew only pushes a live entry, an expired one stays out. */
    @Test fun aLearnedAddressLivesAtLeast24hAndRenewOnlyExtendsALiveEntry() {
        val ytIp = ip4(142, 250, 4, 91)
        val set = YtIpSet()
        set.learn(ytIp, 0L, ttlSec = 30)
        assertTrue("a 30 s TTL is clamped up to 24 h", set.contains(ytIp, 23 * 3_600_000L))
        assertFalse("gone just after 24 h", set.contains(ytIp, 24 * 3_600_000L + 1))
        val renewed = YtIpSet()
        renewed.learn(ytIp, 0L)
        renewed.renew(ytIp, 20 * 3_600_000L)
        assertTrue("a blocked packet at +20 h extends it to +44 h", renewed.contains(ytIp, 43 * 3_600_000L))
        val dead = YtIpSet()
        dead.learn(ytIp, 0L)
        dead.renew(ytIp, 25 * 3_600_000L)
        assertFalse("renew never revives an expired entry", dead.contains(ytIp, 25 * 3_600_000L))
        row("lifetime of a learned YouTube address", "no leak", "learn: TTL clamped to the 24 h floor; renew extends only a live entry and never adds one")
    }

    /* IPv6-only network: the tun is built without IPv6 at all, so the ICMPv6 sink cannot run. Every IPv6 packet the
       browser sends leaves outside the tunnel, uninspected. */
    @Test fun aKnownIpv6OnlyNetworkBuildsATunWithNoIpv6AndNoSink() {
        assertFalse(VpnPlan.dualStackFor(known = true, hasV4 = false))
        assertFalse("no ::/0 route", VpnPlan.routes(hasV4 = false).any { it.first == "::" })
        assertFalse("no IPv6 address on the tun", VpnPlan.addresses(hasV4 = false).any { it.first == VpnPlan.ADDRESS6 })
        row("IPv6-only network, any IPv6 packet", "not seen by the filter at all", "VpnPlan.routes/addresses(hasV4=false): 0.0.0.0/0 only; the tun loop's ICMPv6 branch cannot run, so 0 IPv6 packets are refused")
    }

    /* On that network the only thing still standing between YouTube and QUIC is the DNS relay: it answers NODATA to AAAA
       for YouTube names, so the browser stays on an IPv4 address it cannot reach. The app says so once per episode. */
    @Test fun onAnIpv6OnlyNetworkOnlyTheDnsRelayStandsBetweenYoutubeAndQuic() {
        assertNotNull("AAAA for a YouTube name is answered NODATA", DnsUtil.nodataFor(q("www.youtube.com", 28)))
        val flat = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        assertTrue("the tun still advertises an IPv4 resolver", flat.contains("addDnsServer(\"8.8.8.8\")"))
        assertTrue("the IPv6-only case is announced to the user", flat.contains("ipv6Notice("))
        row("IPv6-only network, YouTube", "filtered at DNS only; QUIC over IPv6 is never inspected", "DnsUtil.nodataFor(type 28) -> NODATA; no IPv6 in the tun; WatchdogRestart.ipv6Notice announces the limit once")
    }

    @Test fun theIpv6OnlyNoticeIsShownOncePerEpisodeAndClearedWhenTheTunIsDualStackAgain() {
        val flag = MemoryFlag()
        var shows = 0
        var clears = 0
        WatchdogRestart.ipv6Notice(false, flag, { shows++ }, { clears++ })
        WatchdogRestart.ipv6Notice(false, flag, { shows++ }, { clears++ })
        assertEquals("one notice per episode, not one per tick", 1, shows)
        WatchdogRestart.ipv6Notice(true, flag, { shows++ }, { clears++ })
        assertEquals("cleared when IPv4 is back", 1, clears)
        assertFalse("the next episode announces again", flag.shown)
        row("IPv6-only network, what the user sees", "announced once", "WatchdogRestart.ipv6Notice: show once per episode, clear when the tun is dual-stack again")
    }
}
