package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * lane/red10 (read at lane/rc-1.39-r12-premerge): UdpNat, YtIpSet/UdpPolicy, DnsUtil (NODATA/NXDOMAIN/aRecords), DohBlock, IcmpLimiter, DnsTcpFramer.
 * Pure JVM, no Android. Written from reading; NOT compiled, NOT run, no SHA. SYNTHETIC packets and tuples.
 * Tags: [guard] expected PASS (pins a property that holds by reading), [RED] expected to fail, [DECISION] RED only if you want that property (the code may be deliberate).
 * Real-device facts NOT verified here: FD/thread ceilings of the phone, what Chrome does with DoH/DoQ, which hosts YouTube really uses.
 */
class VpnUdpDnsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d

    // ---------- wire helpers
    private fun query(name: String, qtype: Int, rd: Boolean = true, qdcount: Int = 1, extraLabelBytes: Boolean = false): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(byteArrayOf(0x12, 0x34, if (rd) 0x01 else 0x00, 0x00, 0x00, qdcount.toByte(), 0, 0, 0, 0, 0, 0))
        for (l in name.trimEnd('.').split('.')) { val b = l.toByteArray(Charsets.ISO_8859_1); o.write(b.size); o.write(b) }
        o.write(0); o.write(qtype shr 8); o.write(qtype and 0xFF); o.write(0); o.write(1)
        return o.toByteArray()
    }
    private fun rcode(r: ByteArray) = r[3].toInt() and 0x0F
    private fun u16(r: ByteArray, o: Int) = DnsUtil.u16(r, o)

    // ======================================================== YtIpSet / UdpPolicy
    /** [decision: 24 h is intended] learn() clamps the DNS TTL to [ttlFloorMs, ttlCapMs], both 24 h by default: a QUIC flow to the address outlives the DNS TTL, so the answer's own TTL does not shorten the entry. */
    @Test fun aDnsAnswerWithTtl60KeepsTheAddressForTheFloor() {
        val s = YtIpSet(); val x = ip(142, 250, 1, 1)
        s.learn(x, 0, ttlSec = 60)
        assertTrue("kept 2 minutes after a 60 s TTL", s.contains(x, 120_000))
        assertTrue(s.contains(x, 86_399_999)); assertFalse(s.contains(x, 86_400_000))
    }
    /** [decision: LRU, RED before the fix] renew() overwrote the value of an existing key, and a LinkedHashMap in insertion order does not move it. So the address that is renewed all day is still the ELDEST and the first to go when the set is full. */
    @Test fun anAddressRenewedByLiveQuicSurvivesOverflow() {
        val s = YtIpSet(maxEntries = 4)
        for (i in 1..4) s.learn(ip(10, 0, 0, i), 0)
        s.renew(ip(10, 0, 0, 1), 120_000)
        s.learn(ip(10, 0, 0, 5), 120_000)
        assertTrue("renewed address was evicted first", s.contains(ip(10, 0, 0, 1), 121_000))
    }
    /** [decision: kept, see docs] An address that is both a YouTube address and a non-YouTube one (shared Google front ends) and loses its YouTube entry (overflow here) is FORWARDED on UDP 443 while its "other" entry lives. Pinned, not changed. */
    @Test fun aSharedAddressEvictedFromTheYouTubeSetIsForwarded_pin() {
        val s = YtIpSet(maxEntries = 2); val x = ip(142, 250, 4, 4)
        s.learnOther(x, 0); s.learn(x, 0); s.learn(ip(10, 0, 0, 1), 1); s.learn(ip(10, 0, 0, 2), 2)
        assertFalse("fixture: x is no longer in the YouTube set", s.contains(x, 3))
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(x, 443, s, 3))
    }
    /** [decision: kept, known limit, see docs] DohBlock refuses TCP 443 to DoH addresses only. UDP 443 (DoH over HTTP/3) to such an address is forwarded once some answer for a non-YouTube name carried it. Pinned. */
    @Test fun udp443ToAWellKnownDohAddressIsForwarded_pin() {
        val s = YtIpSet(); val d = ip(8, 8, 8, 8)
        s.learnOther(d, 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(d, 443, s, 1))
    }
    /** [DECISION, pin] UDP 853 (DNS over QUIC) to anything is forwarded: names invisible to the relay. Not a default of Chrome as far as I know (unverified). */
    @Test fun udp853IsForwardedToday_pin() {
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(8, 8, 8, 8), 853, YtIpSet(), 0))
    }
    /** [guard] the classification matrix. */
    @Test fun classifyMatrix() {
        val s = YtIpSet(); val yt = ip(142, 250, 9, 9); val other = ip(93, 184, 216, 34)
        s.learn(yt, 0); s.learnOther(other, 0)
        assertEquals(UdpAction.DNS, UdpPolicy.classify(ip(1, 2, 3, 4), 53, s, 1))
        assertEquals(UdpAction.DNS, UdpPolicy.classify(yt, 53, s, 1))
        for (a in listOf(ip(0, 1, 2, 3), ip(127, 0, 0, 1), ip(224, 0, 0, 251), ip(239, 255, 255, 250), ip(255, 255, 255, 255)))
            assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(a, 5353, s, 1))
        for (p in listOf(443, 80, 8443, 3478, 12345)) assertEquals("yt port $p", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(yt, p, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(93, 184, 216, 35), 443, s, 1))      // 443 to an address never seen resolved
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(other, 443, s, 1))
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(93, 184, 216, 35), 3478, s, 1))             // not 443: forwarded
    }
    /** [guard] a "known other" address stops being known after its TTL, and an expired YouTube address is removed. */
    @Test fun expiryBoundaries() {
        val s = YtIpSet(otherTtlMs = 300_000); val o = ip(93, 184, 216, 34); val y = ip(142, 250, 9, 9)
        s.learnOther(o, 0); assertTrue(s.knownOther(o, 299_999)); assertFalse(s.knownOther(o, 300_000))
        s.learn(y, 0); assertTrue(s.contains(y, 86_399_999)); assertFalse(s.contains(y, 86_400_000)); assertEquals(0, s.size)
    }
    /** [guard] sets stay bounded under a flood of distinct addresses. */
    @Test fun setsAreBounded() {
        val s = YtIpSet(maxEntries = 100)
        for (i in 0 until 50_000) { s.learn(ip(10, (i shr 16) and 255, (i shr 8) and 255, i and 255), 0); s.learnOther(ip(11, (i shr 16) and 255, (i shr 8) and 255, i and 255), 0) }
        assertTrue(s.size <= 100)
    }
    /** [guard] name matching: case, trailing dots, look-alikes, punycode, Unicode homoglyphs, embedded NUL. */
    @Test fun ytNameMatching() {
        for (n in listOf("youtube.com", "WWW.YouTube.COM", "m.youtube.com.", "youtube.com..", "youtu.be", "i.ytimg.com", "r1---sn-abc.googlevideo.com", "yt3.ggpht.com", "www.youtube-nocookie.com", "xn--abc.youtube.com", " youtube.com"))
            assertTrue(n, YtIpSet.isYtName(n))
        for (n in listOf("notyoutube.com", "youtube.com.evil.net", "evilyoutu.be", "youtube.co", "xn--youtube-9ca.com", "y\u043eutube.com", "youtube.com\u0000", "", ".", "ytimg.com.evil", "googlevideo.com.cn"))
            assertFalse(n, YtIpSet.isYtName(n))
    }
    /** [decision 6] DoH host list: the listed name and its subdomains; a provider not in the list is not blocked. */
    @Test fun dohNameMatching() {
        for (n in listOf("dns.google", "DNS.GOOGLE.", "Chrome.Cloudflare-DNS.com", "dns.quad9.net")) assertTrue(n, DohBlock.isDohName(n))
        assertTrue("a subdomain of a DoH host is covered (decision 6)", DohBlock.isDohName("x.dns.google")); assertFalse("dot boundary", DohBlock.isDohName("notdns.google"))
        assertFalse(DohBlock.isDohName("doh.example.net"))
    }
    /** [guard] DoH TCP refusal only on 443 and only to the listed addresses. */
    @Test fun dohTcpRefusal() {
        assertTrue(DohBlock.refuseTcp(ip(8, 8, 8, 8), 443)); assertTrue(DohBlock.refuseTcp(ip(1, 0, 0, 1), 443))
        assertFalse(DohBlock.refuseTcp(ip(8, 8, 8, 8), 853)); assertFalse(DohBlock.refuseTcp(ip(8, 8, 8, 8), 80)); assertFalse(DohBlock.refuseTcp(ip(8, 8, 8, 7), 443))
    }

    // ======================================================== DnsUtil: AAAA / HTTPS / DoH names
    /** [guard] AAAA for a YouTube name (any case) is NODATA so the browser stays on IPv4; AAAA for other names is forwarded (null = not answered locally). */
    @Test fun aaaaForYouTubeIsNodataOthersAreForwarded() {
        for (n in listOf("www.youtube.com", "WwW.YoUtUbE.cOm", "m.youtube.com", "r1---sn-x.googlevideo.com", "youtu.be")) {
            val r = DnsUtil.nodataFor(query(n, 28)); assertNotNull(n, r)
            assertEquals(0, rcode(r!!)); assertEquals("ANCOUNT", 0, u16(r, 6)); assertEquals("QDCOUNT kept", 1, u16(r, 4)); assertTrue("QR", (r[2].toInt() and 0x80) != 0)
        }
        assertNull(DnsUtil.nodataFor(query("www.example.com", 28)))
        assertNull(DnsUtil.nodataFor(query("notyoutube.com", 28)))
        assertNotNull("HTTPS/SVCB are blanked for every name (ECH keys)", DnsUtil.nodataFor(query("www.example.com", 65)))
        assertNotNull(DnsUtil.nodataFor(query("www.example.com", 64)))
        assertNull("A records are never answered locally", DnsUtil.nodataFor(query("www.youtube.com", 1)))
    }
    /** [guard] DoH names: NXDOMAIN for any type, also when written in upper case; the user's own Private DNS host (case and trailing dot ignored) still resolves; a throwing setting read fails OPEN. */
    @Test fun dohNxdomainAndTheAllowRule() {
        val q = query("DNS.Google", 1)
        val r = DnsUtil.nxdomainFor(q) { null }; assertNotNull(r); assertEquals(3, rcode(r!!))
        assertNotNull(DnsUtil.nxdomainFor(query("dns.google", 28)) { null })
        assertNull(DnsUtil.nxdomainFor(q) { "Dns.Google." })
        assertNull("setting unreadable: not blocked", DnsUtil.nxdomainFor(q) { throw IllegalStateException("x") })
        assertNull(DnsUtil.nxdomainFor(query("www.example.com", 1)) { null })
    }
    /** [guard] a label containing '.' (0x2E) never builds a name that looks like a YouTube name. */
    @Test fun aDotInsideALabelIsNotASeparator() {
        val o = ByteArrayOutputStream()
        o.write(byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0))
        for (l in listOf("www.youtube", "com")) { o.write(l.length); o.write(l.toByteArray()) }
        o.write(0); o.write(0); o.write(28); o.write(0); o.write(1)
        assertNull(DnsUtil.qname(o.toByteArray()))
    }
    /** [guard] malformed questions: pointer, reserved label type, overlong name, no type/class, one byte short: no answer locally, no exception. */
    @Test fun malformedQuestionsNeverThrow() {
        val good = query("www.youtube.com", 28)
        val ptr = good.copyOf().also { it[12] = 0xC0.toByte() }
        val longName = ByteArrayOutputStream().also { o -> o.write(ByteArray(12)); o.write(ByteArray(0)); repeat(5) { o.write(63); o.write(ByteArray(63) { 'a'.code.toByte() }) }; o.write(0); o.write(byteArrayOf(0, 28, 0, 1)) }.toByteArray()
        for (b in listOf(ptr, good.copyOf(good.size - 1), good.copyOf(16), longName, ByteArray(0), ByteArray(11), ByteArray(40)))
            try { DnsUtil.nodataFor(b); DnsUtil.nxdomainFor(b) { null }; DnsUtil.qname(b); DnsUtil.servfail(b) } catch (t: Throwable) { fail("threw $t for ${b.size} bytes") }
    }
    /** [guard] aRecords: truncated replies, a pointer to itself, a huge ANCOUNT with few bytes, bad rdlength: never throws, never returns more than 64. */
    @Test fun aRecordsToleratesHostileReplies() {
        val q = query("www.youtube.com", 1)
        fun reply(an: Int, vararg rrs: ByteArray): ByteArray = ByteArrayOutputStream().also { o ->
            o.write(q, 0, 2); o.write(0x81); o.write(0x80); o.write(q, 4, 2); o.write(an shr 8); o.write(an and 255); o.write(ByteArray(4)); o.write(q, 12, q.size - 12); rrs.forEach { o.write(it) } }.toByteArray()
        val a = byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 1, 0x2C, 0, 4, 1, 2, 3, 4)
        assertEquals(listOf(ip(1, 2, 3, 4) to 300L), DnsUtil.aRecords(reply(1, a)))
        assertEquals(1, DnsUtil.aRecords(reply(65535, a)).size)
        assertEquals(0, DnsUtil.aRecords(reply(1, a.copyOf(a.size - 2))).size)
        assertEquals(0, DnsUtil.aRecords(reply(1, byteArrayOf(0xC0.toByte(), 0xC, 0, 1, 0, 1, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte()))).size)
        val many = ByteArrayOutputStream().also { o -> repeat(200) { o.write(a) } }.toByteArray()
        assertTrue(DnsUtil.aRecords(reply(200, many)).size <= 64)
        assertEquals(0, DnsUtil.aRecords(ByteArray(5)).size)
    }
    /** [guard] dribbling one byte at a time into the TCP DNS framer: bounded memory and bounded CPU (copy per feed is the cost: 65 537 feeds). */
    @Test fun tcpFramerDribbleIsBounded() {
        val f = DnsTcpFramer(); val msgLen = 65_535
        val data = ByteArray(2 + msgLen); data[0] = 0xFF.toByte(); data[1] = 0xFF.toByte()
        var out = emptyList<ByteArray>(); val t0 = System.currentTimeMillis()
        for (i in data.indices) { out = f.feed(data, i, 1); assertTrue(f.buffered <= 2 + 65_535) }
        assertEquals(1, out.size); assertTrue("took ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(20_000))
        val g = DnsTcpFramer(); g.feed(byteArrayOf(0, 5), 0, 2); assertTrue("length below a header is malformed", g.bad)
    }

    // ======================================================== UdpNat
    private class Env(val maxFlows: Int, idle: Long = 30_000, val maxPerSrc: Int? = null) {
        var next = 0; val closed = ArrayList<Int>(); var failFor = HashSet<UdpNat.Key>(); var creates = 0
        val nat: UdpNat<Int> = if (maxPerSrc == null) UdpNat(maxFlows, idle, { k -> creates++; if (k in failFor) null else next++ }, { closed += it })
                               else UdpNat(maxFlows, idle, { k -> creates++; if (k in failFor) null else next++ }, { closed += it }, maxPerSrc = maxPerSrc)
    }
    private fun key(p: Int, d: Int, dp: Int = 443) = UdpNat.Key(p, d, dp)

    /** [guard] one noisy source port (a single app) can never push another port's flows out; its own oldest go first. */
    @Test fun oneSourcePortCannotEvictAnotherPortsFlows() {
        val e = Env(64)
        val victim = (0 until 4).map { e.nat.get(key(1000, 100 + it), 0)!! }
        for (i in 0 until 500) e.nat.get(key(2000, 1000 + i), i.toLong())
        for (k in 0 until 4) assertNotNull("victim flow $k survives", e.nat.get(key(1000, 100 + k), 600))
        assertEquals("victim flows were created once", 4 + 500, e.creates)
        assertTrue(victim.none { it in e.closed })
        assertTrue(e.nat.size <= 64)
    }
    /** [guard] every flow is closed exactly once (evicted, removed, swept or closeAll), none leaks, none twice. */
    @Test fun everyFlowIsClosedExactlyOnce() {
        val e = Env(16, idle = 1000)
        for (i in 0 until 200) e.nat.get(key(i % 7, i), i.toLong())
        e.nat.remove(key(0, 0)); e.nat.sweep(1_000_000); e.nat.closeAll()
        assertEquals(e.next, e.closed.size); assertEquals(e.closed.size, e.closed.toSet().size); assertEquals(0, e.nat.size)
    }
    /** [guard] a failed open costs no live flow, is not retried inside the back-off, is retried after it, and the memo is bounded. */
    @Test fun failedOpensAreBackedOffAndBounded() {
        val e = Env(4)
        for (i in 0 until 4) e.nat.get(key(1, i), 0)
        val bad = key(2, 99); e.failFor += bad
        assertNull(e.nat.get(bad, 10)); assertEquals(4, e.nat.size); assertTrue("no live flow lost", e.closed.isEmpty())
        val c = e.creates; assertNull(e.nat.get(bad, 500)); assertEquals("no retry inside 1 s", c, e.creates)
        assertNull(e.nat.get(bad, 1_100)); assertEquals("retried after the back-off", c + 1, e.creates)
        for (i in 0 until 5_000) { val k = key(3, 10_000 + i); e.failFor += k; e.nat.get(k, 2_000) }
        assertTrue(e.creates <= c + 1 + 5_000)
    }
    /** [guard] idle sweep: closes at exactly idleMs, replies (touch) keep a flow alive, unknown keys are ignored. */
    @Test fun sweepAndTouch() {
        val e = Env(8, idle = 1000)
        e.nat.get(key(1, 1), 0); e.nat.get(key(1, 2), 0)
        e.nat.touch(key(1, 2), 900); e.nat.touch(key(9, 9), 900)
        assertEquals(1, e.nat.sweep(1000)); assertEquals(1, e.nat.size)
        assertEquals(1, e.nat.sweep(1900)); assertEquals(0, e.nat.size)
    }
    /** [guard] 20 000 distinct destinations from one port with a 64-flow table: bounded size, bounded time (get() counts the table: O(maxFlows) per new flow). */
    @Test fun churnIsBoundedInSizeAndTime() {
        val e = Env(64); val t0 = System.currentTimeMillis()
        for (i in 0 until 20_000) e.nat.get(key(1, i), i.toLong())
        assertTrue(e.nat.size <= 64); assertEquals(20_000 - e.nat.size, e.closed.size)
        assertTrue("took ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000))
    }
    /** [guard] the ICMP limiter: one per (port, destination) per gap, a clock that went back does not block, bounded table. */
    @Test fun icmpLimiter() {
        val l = IcmpLimiter(minGapMs = 200, maxKeys = 512); val k = key(1, 1)
        assertTrue(l.allow(k, 1000)); assertFalse(l.allow(k, 1100)); assertTrue(l.allow(k, 1200))
        assertTrue("clock back", l.allow(k, 100))
        for (i in 0 until 10_000) l.allow(key(i, i), 5000)
        assertTrue(l.size <= 512)
    }
}
