package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * lane/dns-udp-model. Seeded model of the DNS paths: DnsTcpAnswer.answer (DoH NXDOMAIN, HTTPS/SVCB NODATA, resolver, SERVFAIL),
 * DnsUtil.fitReply (UDP reply cut to the client/tun limit) and DnsTcpFramer with the 4096 cap, each against a small reference.
 * Pure JVM, no sockets. Written, NOT yet run (no gradle on the host).
 */
class DnsPipelineModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun name(rnd: java.util.Random): String {
        val pick = rnd.nextInt(6)
        val base = when (pick) {
            0 -> DohBlock.NAMES.toList().sorted()[rnd.nextInt(DohBlock.NAMES.size)]
            1 -> "sub" + rnd.nextInt(9) + "." + DohBlock.NAMES.toList().sorted()[rnd.nextInt(DohBlock.NAMES.size)]
            2 -> "www.youtube.com"
            3 -> "not" + DohBlock.NAMES.toList().sorted()[rnd.nextInt(DohBlock.NAMES.size)]
            else -> "host" + rnd.nextInt(1000) + ".example.org"
        }
        return base.map { if (rnd.nextBoolean()) it.uppercaseChar() else it }.joinToString("")
    }
    private fun query(rnd: java.util.Random, nm: String, qtype: Int, edns: Int): ByteArray {
        val o = ByteArrayOutputStream()
        val id = rnd.nextInt(65536)
        o.write(id shr 8); o.write(id and 255)
        o.write(if (rnd.nextBoolean()) 1 else 0); o.write(0)
        o.write(0); o.write(1); o.write(0); o.write(0); o.write(0); o.write(0); o.write(0); o.write(if (edns > 0) 1 else 0)
        for (l in nm.split('.')) { o.write(l.length); o.write(l.toByteArray(Charsets.ISO_8859_1)) }
        o.write(0); o.write(qtype shr 8); o.write(qtype and 255); o.write(0); o.write(1)
        if (edns > 0) { o.write(0); o.write(0); o.write(41); o.write(edns shr 8); o.write(edns and 255); for (k in 0 until 6) o.write(0) }
        return o.toByteArray()
    }
    /** a NOERROR reply: id and question of [q], [n] A records */
    private fun reply(q: ByteArray, n: Int): ByteArray {
        val qe = DnsUtil.questionEnd(q); val o = ByteArrayOutputStream()
        o.write(q, 0, 2); o.write(0x81); o.write(0x80); o.write(0); o.write(1); o.write(n shr 8); o.write(n and 255); o.write(0); o.write(0); o.write(0); o.write(0)
        o.write(q, 12, qe - 12)
        for (k in 0 until n) { o.write(0xC0); o.write(0x0C); o.write(0); o.write(1); o.write(0); o.write(1); o.write(0); o.write(0); o.write(1); o.write(0); o.write(0); o.write(4); o.write(1); o.write(2); o.write(3); o.write(k and 255) }
        return o.toByteArray()
    }
    private fun wellFormed(q: ByteArray) = q.size >= 17 && DnsUtil.questionEnd(q) > 0 && DnsUtil.u16(q, 4) == 1 && (q[2].toInt() and 0xF8) == 0
    private fun refDoh(n: String): Boolean = DohBlock.NAMES.any { n == it || n.endsWith(".$it") }

    @Test fun tcpAnswerFollowsTheOrderNodataNxdomainResolverServfailAndAlwaysMatchesTheQuery() {
        val rnd = java.util.Random(0xD15L)
        var resolverCalls = 0; var fromResolver = 0
        repeat(4000) { step ->
            val nm = name(rnd)
            val qtype = intArrayOf(1, 28, 64, 65, 16, 255, 5)[rnd.nextInt(7)]
            var q = query(rnd, nm, qtype, if (rnd.nextInt(3) == 0) 512 + rnd.nextInt(4000) else 0)
            when (rnd.nextInt(6)) {
                0 -> q = q.copyOf(rnd.nextInt(q.size + 1))
                1 -> if (q.isNotEmpty()) q[rnd.nextInt(q.size)] = rnd.nextInt(256).toByte()
                2 -> q[2] = (q[2].toInt() or 0x80).toByte()
                else -> {}
            }
            val mode = rnd.nextInt(4)   // 0 answer, 1 null, 2 throws, 3 SERVFAIL reply
            val allowHost: String? = if (rnd.nextInt(4) == 0) nm.lowercase() else null
            val before = resolverCalls
            val res: (ByteArray) -> ByteArray? = { x -> resolverCalls++
                when (mode) { 0 -> if (wellFormed(x)) reply(x, rnd.nextInt(5)) else null; 1 -> null; 2 -> throw IllegalStateException("x"); else -> DnsUtil.servfail(x) } }
            val a = DnsTcpAnswer.answer(q, { allowHost }, res)
            val ctx = "step $step q=${q.joinToString("") { "%02x".format(it) }} mode=$mode"
            if (q.size < 12) { assertNull(ctx, a); return@repeat }
            assertNotNull(ctx, a); a!!
            assertTrue(ctx, a.size >= 12)
            assertEquals("txid $ctx", DnsUtil.u16(q, 0), DnsUtil.u16(a, 0))
            assertTrue("QR set $ctx", (a[2].toInt() and 0x80) != 0)
            if (wellFormed(q)) {
                assertTrue("a reply to the query $ctx", DnsUtil.isReplyTo(q, a))
                val n = DnsUtil.qname(q)
                val rc = a[3].toInt() and 15
                val wt = DnsUtil.u16(q, DnsUtil.questionEnd(q) - 4)   /* the wire qtype: a mutation above may have rewritten the generated one */
                val nodata = wt == 64 || wt == 65 || (wt == 28 && n != null && YtIpSet.isYtName(n))
                if (nodata) { assertEquals("nodata rcode $ctx", 0, rc); assertEquals("nodata an $ctx", 0, DnsUtil.u16(a, 6)); assertEquals(before, resolverCalls) }
                else if (n != null && refDoh(n) && !(allowHost != null && allowHost.trim().trimEnd('.').lowercase() == n)) {
                    assertEquals("NXDOMAIN $ctx", 3, rc); assertEquals("DoH name never reaches the resolver $ctx", before, resolverCalls)
                } else { assertEquals("resolver asked once $ctx", before + 1, resolverCalls); fromResolver++
                    if (mode >= 1 && mode != 3) assertEquals("resolver failure gives SERVFAIL $ctx", 2, rc) }
            }
        }
        assertTrue("the run reached the resolver", fromResolver > 100)
    }

    @Test fun fitReplyNeverExceedsTheLimitAndAnOversizedReplyBecomesAMatchingTc() {
        val rnd = java.util.Random(0xF17L)
        var cut = 0; var kept = 0
        repeat(2000) { step ->
            val q = query(rnd, name(rnd).take(60), 1, if (rnd.nextBoolean()) 512 + rnd.nextInt(4000) else 0)
            if (!wellFormed(q)) return@repeat
            val raw = reply(q, rnd.nextInt(120))
            val lim = minOf(DnsUtil.clientPayload(q), DnsUtil.TUN_MAX_PAYLOAD)
            val f = DnsUtil.fitReply(q, raw)
            val ctx = "step $step raw=${raw.size} lim=$lim"
            assertTrue("never above the limit $ctx", f.size <= lim)
            assertTrue("still a reply to the query $ctx", DnsUtil.isReplyTo(q, f))
            if (raw.size <= lim) { assertSame(ctx, raw, f); kept++ }
            else {
                cut++
                assertTrue("TC $ctx", (f[2].toInt() and 0x02) != 0)
                assertEquals("qd $ctx", 1, DnsUtil.u16(f, 4))
                for (k in 6..11) assertEquals("counts zero $ctx", 0, f[k].toInt())
                assertEquals("cut right after the question $ctx", DnsUtil.questionEnd(raw), f.size)
            }
        }
        assertTrue(cut > 100 && kept > 100)
    }

    @Test fun framerAgreesWithAReferenceUnderTheBridgeCapForAnyChunking() {
        val cap = DNS_QUERY_MAX
        for (seed in 1L..40L) {
            val rnd = java.util.Random(seed)
            val msgs = ArrayList<ByteArray>(); val stream = ByteArrayOutputStream()
            val count = 1 + rnd.nextInt(12)
            var expectBadAt = -1
            for (i in 0 until count) {
                val len = when (rnd.nextInt(10)) { 0 -> rnd.nextInt(12); 1 -> cap + rnd.nextInt(3) - 1; 2 -> cap + 1 + rnd.nextInt(2000); else -> 12 + rnd.nextInt(300) }
                if (len < 12 || len > cap) { stream.write(len shr 8); stream.write(len and 255); expectBadAt = i; break }
                val m = ByteArray(len).also { rnd.nextBytes(it) }
                msgs.add(m); stream.write(len shr 8); stream.write(len and 255); stream.write(m)
            }
            val all = stream.toByteArray(); val fr = DnsTcpFramer(cap); val got = ArrayList<ByteArray>()
            var p = 0
            while (p < all.size) {
                val n = minOf(all.size - p, 1 + rnd.nextInt(if (rnd.nextBoolean()) 7 else 1500))
                got.addAll(fr.feed(all, p, n)); p += n
                assertTrue("seed $seed buffered ${fr.buffered}", fr.buffered <= cap + 2)
            }
            assertEquals("seed $seed message count", msgs.size, got.size)
            for (i in msgs.indices) assertArrayEquals("seed $seed msg $i", msgs[i], got[i])
            assertEquals("seed $seed bad", expectBadAt >= 0, fr.bad)
            if (fr.bad) assertEquals("seed $seed nothing held after bad", 0, fr.buffered)
        }
    }
}
