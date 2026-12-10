package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/dns-tcp-udp-oracle. SYNTHETIC, pure JVM, seeded. Written from reading the code, NOT run (nothing is compiled on the host).
 * Independent oracle for DnsTcpFramer (2-byte length framing), the DnsUtil name/EDNS/TC helpers and YtIpSet.learnFromDns.
 * Expected outcome of every test: PASS on 093c07e1 (no hole found); each one pins a behaviour so a later change cannot break it silently.
 */
class DnsTcpUdpOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun w16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun enc(vararg labels: String): ByteArray {
        var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(Charsets.ISO_8859_1); return o + byteArrayOf(0)
    }
    private fun query(id: Int, flags: Int, type: Int, nm: ByteArray, extra: ByteArray = ByteArray(0), ar: Int = 0): ByteArray =
        w16(id) + w16(flags) + w16(1) + w16(0) + w16(0) + w16(ar) + nm + w16(type) + w16(1) + extra
    private fun opt(payload: Int) = byteArrayOf(0) + w16(41) + w16(payload) + byteArrayOf(0, 0, 0, 0) + w16(0)
    private fun ipBytes(ip: Int) = byteArrayOf((ip shr 24).toByte(), (ip shr 16).toByte(), (ip shr 8).toByte(), ip.toByte())
    private fun aReply(q: ByteArray, ips: List<Int>, ttl: Long = 60, flags: Int = 0x8180): ByteArray {
        var r = q.copyOf(DnsUtil.questionEnd(q))
        r[2] = (flags shr 8).toByte(); r[3] = flags.toByte(); r[6] = 0; r[7] = ips.size.toByte(); r[10] = 0; r[11] = 0
        for (ip in ips) r += byteArrayOf(0xC0.toByte(), 12) + w16(1) + w16(1) + ipBytes(ttl.toInt()) + w16(4) + ipBytes(ip)
        return r
    }
    private fun fr(m: ByteArray) = w16(m.size) + m

    /* ---------- DNS over TCP framing ---------- */

    @Test fun framerAgreesWithTheReferenceForAnyChunking() {
        val rnd = Random(0x5EED)
        repeat(400) { case ->
            val msgs = (0 until 1 + rnd.nextInt(8)).map { ByteArray(12 + rnd.nextInt(300)).also { m -> rnd.nextBytes(m) } }
            var stream = ByteArray(0); for (m in msgs) stream += fr(m)
            val badTail = rnd.nextInt(3) == 0
            if (badTail) { stream += w16(rnd.nextInt(12)); stream += ByteArray(rnd.nextInt(20)) }   /* length 0..11: smaller than a DNS header */
            val fm = DnsTcpFramer(); val got = ArrayList<ByteArray>()
            var p = 0
            while (p < stream.size) {
                val n = minOf(stream.size - p, if (rnd.nextInt(3) == 0) 1 else 1 + rnd.nextInt(40))
                val out = fm.feed(stream, p, n)
                if (fm.bad && !badTail) fail("case $case: bad without a bad length")
                if (fm.bad) assertEquals("case $case: nothing is buffered after bad", 0, fm.buffered)
                got.addAll(out); p += n
            }
            assertEquals("case $case count", msgs.size, got.size)
            msgs.forEachIndexed { i, m -> assertArrayEquals("case $case msg $i", m, got[i]) }
            assertEquals("case $case bad", badTail, fm.bad)
            assertTrue("after bad (or at a clean end) a feed returns nothing new", fm.feed(fr(msgs[0]), 0, msgs[0].size + 2).let { if (badTail) it.isEmpty() else it.size == 1 })
        }
    }

    @Test fun twoMessagesBackToBackAndSplitInsideTheLengthPrefix() {
        val a = query(1, 0x0100, 1, enc("a", "com")); val b = query(2, 0x0100, 28, enc("b", "org"))
        val s = fr(a) + fr(b)
        for (cut in 0..s.size) {
            val fm = DnsTcpFramer(); val o = fm.feed(s, 0, cut) + fm.feed(s, cut, s.size - cut)
            assertEquals("cut $cut", 2, o.size); assertArrayEquals(a, o[0]); assertArrayEquals(b, o[1]); assertFalse(fm.bad); assertEquals(0, fm.buffered)
        }
    }

    @Test fun lengthZeroAndBelowAHeaderIsBadAndEarlierMessagesStillCome() {
        val a = query(1, 0x0100, 1, enc("a", "com"))
        for (n in 0..11) {
            val fm = DnsTcpFramer(); val s = fr(a) + w16(n) + ByteArray(5)
            val o = fm.feed(s, 0, s.size)
            assertEquals("length $n", 1, o.size); assertTrue(fm.bad); assertEquals(0, fm.buffered)
            assertTrue(fm.feed(fr(a), 0, a.size + 2).isEmpty())
        }
        val ok = DnsTcpFramer(); val twelve = ByteArray(12); assertEquals(1, ok.feed(fr(twelve), 0, 14).size); assertFalse(ok.bad)
    }

    @Test fun largestMessageAndTruncatedLargestStayWithinTheBound() {
        val big = ByteArray(65535).also { Random(1).nextBytes(it) }
        val fm = DnsTcpFramer(); val s = fr(big)
        var got = 0
        var p = 0
        while (p < s.size) { val n = minOf(s.size - p, 1400); got += fm.feed(s, p, n).size; p += n; assertTrue("buffered ${fm.buffered}", fm.buffered <= 65537 + 1400) }
        assertEquals(1, got); assertEquals(0, fm.buffered)
        val cut = DnsTcpFramer(); cut.feed(s, 0, 40000); assertEquals(40000, cut.buffered); assertFalse(cut.bad)
        val tiny = DnsTcpFramer(); val m = ByteArray(3000).also { Random(2).nextBytes(it) }; val ts = fr(m); var o = 0
        for (i in ts.indices) o += tiny.feed(ts, i, 1).size
        assertEquals(1, o)
    }

    /* ---------- names, labels, QNAME length ---------- */

    private fun label(n: Int) = "a".repeat(n)

    @Test fun qnameLengthAndLabelBoundaries() {
        val ok255 = enc(label(63), label(63), label(63), label(61))   /* 64*3 + 62 + 1 = 255 encoded bytes */
        assertEquals(255, ok255.size)
        val q = query(1, 0x0100, 1, ok255)
        assertEquals(12 + 255 + 4, DnsUtil.questionEnd(q)); assertNotNull(DnsUtil.qname(q))
        val bad256 = enc(label(63), label(63), label(63), label(62))
        assertEquals(256, bad256.size)
        val q2 = query(1, 0x0100, 1, bad256)
        assertEquals(-1, DnsUtil.questionEnd(q2)); assertNull(DnsUtil.qname(q2)); assertNull(DnsUtil.nodataFor(query(1, 0x0100, 65, bad256)))
        assertNotEquals(-1, DnsUtil.questionEnd(query(1, 0x0100, 1, enc(label(63), "com"))))
        val l64 = query(1, 0x0100, 1, enc(label(64), "com"))
        assertEquals(-1, DnsUtil.questionEnd(l64)); assertNull(DnsUtil.qname(l64))
        /* a compression pointer or a reserved label type in a question is malformed */
        for (first in intArrayOf(0xC0, 0x80, 0x40)) {
            val raw = byteArrayOf(first.toByte(), 12) + enc("com")
            val qq = w16(1) + w16(0x0100) + w16(1) + w16(0) + w16(0) + w16(0) + raw + w16(1) + w16(1)
            assertEquals(-1, DnsUtil.questionEnd(qq)); assertNull(DnsUtil.qname(qq))
        }
    }

    /* ---------- HTTPS / SVCB / AAAA filter and pass-through ---------- */

    @Test fun httpsSvcbAreBlankedForEveryNameAndEverythingElseIsUntouched() {
        val rnd = Random(0xD15)
        repeat(600) { i ->
            val nm = enc("h" + rnd.nextInt(1000), "x" + rnd.nextInt(50), if (rnd.nextBoolean()) "org" else "net")
            val type = intArrayOf(1, 2, 5, 15, 16, 28, 33, 64, 65, 255)[rnd.nextInt(10)]
            val q = query(rnd.nextInt(65536), 0x0100, type, nm, if (rnd.nextBoolean()) opt(1232) else ByteArray(0), 0)
            val r = DnsUtil.nodataFor(q)
            if (type == 64 || type == 65) {
                assertNotNull("case $i type $type", r)
                assertEquals(DnsUtil.questionEnd(q), r!!.size); assertEquals(0x8180, DnsUtil.u16(r, 2)); assertEquals(1, DnsUtil.u16(r, 4))
                for (k in 6..11) assertEquals(0, r[k].toInt())
                assertArrayEquals(q.copyOfRange(0, 2), r.copyOfRange(0, 2)); assertArrayEquals(q.copyOfRange(12, r.size), r.copyOfRange(12, r.size))
            } else assertNull("case $i type $type must pass through", r)
            assertNull("case $i a non-DoH name is never NXDOMAIN", DnsUtil.nxdomainFor(q) { null })
        }
        assertNotNull(DnsUtil.nodataFor(query(1, 0x0100, 28, enc("WwW", "YouTube", "COM"))))
        assertNull(DnsUtil.nodataFor(query(1, 0x0100, 28, enc("www", "youtube", "com", "evil", "org"))))
    }

    /* ---------- EDNS0, TC ---------- */

    @Test fun ednsPayloadSizeAndTruncation() {
        val nm = enc("www", "example", "com")
        assertEquals(512, DnsUtil.clientPayload(query(1, 0x0100, 1, nm)))
        assertEquals(4096, DnsUtil.clientPayload(query(1, 0x0100, 1, nm, opt(4096), 1)))
        assertEquals(512, DnsUtil.clientPayload(query(1, 0x0100, 1, nm, opt(100), 1)))
        assertEquals(65535, DnsUtil.clientPayload(query(1, 0x0100, 1, nm, opt(65535), 1)))
        val q = query(7, 0x0100, 1, nm, opt(4096), 1)
        val small = aReply(query(7, 0x0100, 1, nm), listOf(0x01020304))
        assertSame("a reply that fits is returned as it is", small, DnsUtil.fitReply(q, small))
        val big = aReply(query(7, 0x0100, 1, nm), (1..60).toList()).let { it + ByteArray(1600 - it.size) }   /* over the tun limit although the client takes 4096 */
        val t = DnsUtil.fitReply(q, big)
        assertEquals(DnsUtil.questionEnd(big), t.size); assertTrue((t[2].toInt() and 0x02) != 0); assertTrue((t[2].toInt() and 0x80) != 0)
        for (k in 6..11) assertEquals(0, t[k].toInt())
        val noEdns = query(7, 0x0100, 1, nm)
        val mid = aReply(noEdns, (1..30).toList()).let { it + ByteArray(600 - it.size) }
        assertTrue(DnsUtil.fitReply(noEdns, mid).size < mid.size)   /* 600 B over the 512 B a client without EDNS takes */
        val exact = aReply(noEdns, (1..25).toList()).let { it + ByteArray(512 - it.size) }
        assertSame(exact, DnsUtil.fitReply(noEdns, exact))
        val upstreamTc = aReply(noEdns, listOf(1)).also { it[2] = (it[2].toInt() or 0x02).toByte() }
        assertSame("a TC reply that fits goes through byte for byte", upstreamTc, DnsUtil.fitReply(noEdns, upstreamTc))
    }

    /* ---------- hostile replies: no throw, no loop, bounded work ---------- */

    @Test fun pointerLoopsDeepChainsAndLyingCountsTerminate() {
        val nm = enc("www", "youtube", "com"); val q = query(1, 0x0100, 1, nm)
        val head = w16(1) + w16(0x8180)
        val selfPtr = head + w16(1) + w16(5) + w16(0) + w16(0) + byteArrayOf(0xC0.toByte(), 12) + w16(1) + w16(1)   /* the question name is a pointer to itself */
        val chain = head + w16(0) + w16(64) + w16(0) + w16(0) + ByteArray(64 * 12).also { for (k in 0 until 64) { it[k * 12] = 0xC0.toByte(); it[k * 12 + 1] = (12 + k * 12).toByte() } }
        val lying = head + w16(65535) + w16(65535) + w16(65535) + w16(65535) + ByteArray(2000)
        val zeroes = head + w16(65535) + w16(0) + w16(0) + w16(0) + ByteArray(60000)
        for (r in listOf(selfPtr, chain, lying, zeroes)) {
            val t0 = System.nanoTime()
            assertTrue(DnsUtil.aRecords(r).size <= 64)
            val y = YtIpSet(); y.learnFromDns(q, r, 0L); assertTrue(y.size <= 64)
            DnsUtil.isReplyTo(q, r); DnsUtil.fitReply(q, r); DnsUtil.clientPayload(r); DnsUtil.servfail(r)
            assertTrue("slow", (System.nanoTime() - t0) / 1_000_000 < com.ytfocus.app.Slow.ms(3000))
        }
    }

    @Test fun seededMutationsNeverThrowAndNeverGrow() {
        val rnd = Random(0xBEEF)
        val nm = enc("rr1---sn-abc", "googlevideo", "com"); val q = query(9, 0x0100, 1, nm, opt(1232), 1)
        val base = aReply(query(9, 0x0100, 1, nm), listOf(0x01020304, 0x05060708))
        repeat(5000) { i ->
            var r = base.copyOf(rnd.nextInt(base.size + 1) + if (rnd.nextInt(4) == 0) 1400 else 0)
            repeat(rnd.nextInt(6)) { if (r.isNotEmpty()) r[rnd.nextInt(r.size)] = rnd.nextInt(256).toByte() }
            var qq = q.copyOf(rnd.nextInt(q.size + 1)); if (qq.isNotEmpty() && rnd.nextBoolean()) qq[rnd.nextInt(qq.size)] = rnd.nextInt(256).toByte()
            try {
                assertTrue(DnsUtil.aRecords(r).size <= 64)
                val f = DnsUtil.fitReply(qq, r)
                assertTrue("case $i fitReply grew", f.size <= r.size)
                if (r.size > DnsUtil.TUN_MAX_PAYLOAD && f.size >= 3) assertTrue("case $i TC", (f[2].toInt() and 0x02) != 0)
                DnsUtil.isReplyTo(qq, r); DnsUtil.clientPayload(qq); DnsUtil.servfail(qq); DnsUtil.nodataFor(qq); DnsUtil.nxdomainFor(qq) { null }
                val y = YtIpSet(); y.learnFromDns(qq, r, 0L); assertTrue(y.size <= 64)
            } catch (e: AssertionError) { throw e } catch (e: Throwable) { fail("case $i threw ${e.javaClass.simpleName}") }
        }
    }

    /* ---------- what YtIpSet learns ---------- */

    @Test fun onlyAnswersToYouTubeNamesFillTheYouTubeSet() {
        val now = 1_000_000L
        val yq = query(1, 0x0100, 1, enc("www", "youtube", "com")); val oq = query(2, 0x0100, 1, enc("www", "example", "com"))
        val y = YtIpSet()
        y.learnFromDns(yq, aReply(yq, listOf(0x01020304, 0x05060708)), now)
        y.learnFromDns(oq, aReply(oq, listOf(0x0A0A0A0A)), now)
        assertTrue(y.contains(0x01020304, now)); assertTrue(y.contains(0x05060708, now)); assertFalse(y.contains(0x0A0A0A0A, now))
        assertTrue(y.knownOther(0x0A0A0A0A, now)); assertFalse(y.knownOther(0x01020304, now))
        val h = YtIpSet(); h.learnFromDns(yq, aReply(yq, (1..100).toList()), now)
        assertEquals("at most 64 records are read", 64, h.size)
        /* an HTTPS(65) answer carrying ech and ipv4hint adds nothing: only type 1 records are addresses */
        val hq = query(3, 0x0100, 65, enc("www", "youtube", "com")); val rec = byteArrayOf(0xC0.toByte(), 12) + w16(65) + w16(1) + ipBytes(60) + w16(8) + ByteArray(8)
        val hr = hq.copyOf(DnsUtil.questionEnd(hq)).also { it[2] = 0x81.toByte(); it[3] = 0x80.toByte(); it[7] = 1 } + rec
        assertTrue(DnsUtil.aRecords(hr).isEmpty())
    }
}
