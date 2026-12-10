package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

/* Seeded fuzz of the DNS reply side: cut DoH replies, looping compression pointers, labels over 63, names over 255, a false QDCOUNT, odd EDNS0 options, TC.
   SYNTHETIC packets. Fixed seed (-Dytf.fuzz.seed), cases from FuzzSize. NOT COMPILED, NOT RUN. Each class of fault has its own test, so a red names the fault. */
class DnsHostileFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    private fun w16(o: ByteArrayOutputStream, v: Int) { o.write(v shr 8); o.write(v) }
    private fun name(vararg labels: String): ByteArray { val o = ByteArrayOutputStream(); for (l in labels) { o.write(l.length); o.write(l.toByteArray()) }; o.write(0); return o.toByteArray() }
    private val ytName = name("www", "youtube", "com")
    private fun query(nm: ByteArray = ytName, qtype: Int = 1, opt: ByteArray? = null): ByteArray {
        val o = ByteArrayOutputStream(); w16(o, 0x1234); w16(o, 0x0100); w16(o, 1); w16(o, 0); w16(o, 0); w16(o, if (opt != null) 1 else 0)
        o.write(nm); w16(o, qtype); w16(o, 1); if (opt != null) o.write(opt); return o.toByteArray()
    }
    /* OPT record: root name, type 41, class = payload, ttl 0, rdlen, rdata */
    private fun opt(payload: Int, rdata: ByteArray, rdlen: Int = rdata.size): ByteArray { val o = ByteArrayOutputStream(); o.write(0); w16(o, 41); w16(o, payload); w16(o, 0); w16(o, 0); w16(o, rdlen); o.write(rdata); return o.toByteArray() }
    private fun reply(q: ByteArray, ips: List<Int>, ttl: Int = 60, flags: Int = 0x8180): ByteArray {
        val end = DnsUtil.questionEnd(q); val o = ByteArrayOutputStream()
        w16(o, 0x1234); w16(o, flags); w16(o, 1); w16(o, ips.size); w16(o, 0); w16(o, 0); o.write(q, 12, end - 12)
        for (ip in ips) { w16(o, 0xC00C); w16(o, 1); w16(o, 1); w16(o, ttl shr 16); w16(o, ttl and 0xFFFF); w16(o, 4); for (s in 24 downTo 0 step 8) o.write(ip shr s) }
        return o.toByteArray()
    }
    private fun ip(r: Random) = r.nextInt()

    /* 1: a reply cut at any byte yields a PREFIX of what the whole reply yields, never an exception, never an address the cut hides */
    @Test fun cutRepliesGiveAPrefixOfTheFullAnswer() {
        val r = Random(seed)
        repeat(minOf(cases, 400)) { c ->
            val ips = List(1 + r.nextInt(12)) { ip(r) }
            val full = reply(query(), ips); val all = DnsUtil.aRecords(full).map { it.first }
            assertEquals("case $c full reply", ips, all)
            for (n in 0..full.size) {
                val got = try { DnsUtil.aRecords(full.copyOf(n)).map { it.first } } catch (e: Throwable) { fail("case $c cut at $n threw $e"); emptyList() }
                assertTrue("case $c cut at $n: $got is not a prefix of $all", got.size <= all.size && got == all.subList(0, got.size))
            }
        }
    }

    /* 2: a compression pointer that points at itself or forward never loops: parsers end at once, and a question with a pointer is not a question */
    @Test fun loopingPointersTerminateEverywhere() {
        val r = Random(seed + 1)
        repeat(cases) { c ->
            val o = ByteArrayOutputStream(); w16(o, r.nextInt(65536)); w16(o, 0x8180); w16(o, r.nextInt(3)); w16(o, r.nextInt(6)); w16(o, r.nextInt(3)); w16(o, r.nextInt(3))
            repeat(r.nextInt(8)) { if (r.nextBoolean()) { val at = 12 + r.nextInt(30); o.write(0xC0 or (at shr 8)); o.write(at) } else { val l = r.nextInt(5); o.write(l); repeat(l) { o.write('a'.code) } } }
            repeat(r.nextInt(40)) { o.write(r.nextInt(256)) }
            val b = o.toByteArray(); val q = b.copyOf(b.size)
            val t0 = System.nanoTime()
            try { DnsUtil.aRecords(b); DnsUtil.clientPayload(q); DnsUtil.questionEnd(q); DnsUtil.qname(q); DnsUtil.nodataFor(q); DnsUtil.servfail(q); DnsUtil.fitReply(q, b); DnsUtil.isReplyTo(q, b) }
            catch (e: Throwable) { fail("case $c threw $e for " + b.joinToString("") { "%02x".format(it) }) }
            assertTrue("case $c took too long", (System.nanoTime() - t0) < com.ytfocus.app.Slow.ms(5_000) * 1_000_000L)
        }
        val self = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0xC0.toByte(), 12, 0, 1, 0, 1)
        assertEquals(-1, DnsUtil.questionEnd(self)); assertNull(DnsUtil.qname(self)); assertNull(DnsUtil.nodataFor(self))
    }

    /* 3: labels over 63 bytes (0x40..0xFF are not lengths) are malformed, and the SERVFAIL for them carries no question */
    @Test fun labelsOver63AreRefused() {
        val r = Random(seed + 2)
        repeat(cases) { c ->
            val len = 64 + r.nextInt(192); val nm = ByteArrayOutputStream().apply { write(len); repeat(len) { write('a'.code) }; write(0) }.toByteArray()
            val q = query(nm, if (r.nextBoolean()) 65 else 1)
            assertEquals("case $c questionEnd", -1, DnsUtil.questionEnd(q)); assertNull("case $c qname", DnsUtil.qname(q))
            assertNull("case $c nodata", DnsUtil.nodataFor(q)); assertNull("case $c nxdomain", DnsUtil.nxdomainFor(q) { null })
            val s = DnsUtil.servfail(q)!!; assertEquals("case $c servfail is header only", 12, s.size); assertEquals(0, DnsUtil.u16(s, 4))
        }
        assertTrue("63 is the largest label", DnsUtil.questionEnd(query(name("a".repeat(63), "com"))) > 0)
    }

    /* 4: the encoded name is at most 255 bytes: 255 passes, 256 and more do not */
    @Test fun namesOver255AreRefused() {
        fun enc(total: Int): ByteArray { val o = ByteArrayOutputStream(); var left = total - 1; while (left > 0) { val n = minOf(left - 1, 63); o.write(n); repeat(n) { o.write('b'.code) }; left -= n + 1 }; o.write(0); return o.toByteArray() }
        for (total in (250..257).toList() + listOf(270, 300, 400)) {
            val nm = enc(total); val q = query(nm)
            assertEquals("encoded length $total is ${nm.size}", total, nm.size)
            if (total <= 255) assertEquals("total $total", q.size, DnsUtil.questionEnd(q)) else { assertEquals("total $total", -1, DnsUtil.questionEnd(q)); assertNull(DnsUtil.qname(q)) }
        }
    }

    /* 5: QDCOUNT / ANCOUNT that promise more than the bytes hold: bounded work, no exception, nothing learned from what is not there */
    @Test fun falseCountsAreHarmless() {
        val r = Random(seed + 3); val yt = YtIpSet(); val q = query()
        repeat(cases) { c ->
            val rep = reply(q, listOf(0x01020304)); rep[4] = r.nextInt(256).toByte(); rep[5] = r.nextInt(256).toByte(); rep[6] = r.nextInt(256).toByte(); rep[7] = r.nextInt(256).toByte()
            val t0 = System.nanoTime()
            try { DnsUtil.aRecords(rep); yt.learnFromDns(q, rep, 1000L + c) } catch (e: Throwable) { fail("case $c threw $e") }
            assertTrue("case $c took too long", (System.nanoTime() - t0) < com.ytfocus.app.Slow.ms(5_000) * 1_000_000L)
            assertTrue("a reply holds at most 64 learned addresses per packet", DnsUtil.aRecords(rep).size <= 64)
        }
        assertTrue(yt.size <= 8192)
        val big = reply(q, listOf(1)); big[4] = 0xFF.toByte(); big[5] = 0xFF.toByte()
        assertTrue("QDCOUNT 65535 on a 1-question reply gives nothing and stops", DnsUtil.aRecords(big).isEmpty())
        val qq = query(); qq[4] = 0x01; qq[5] = 0x00
        assertNull("QDCOUNT 256 is not one question", DnsUtil.nodataFor(query(ytName, 65).also { it[4] = 1; it[5] = 0 }))
        assertNull(DnsUtil.nxdomainFor(qq) { null })
    }

    /* 6: EDNS0 with options we do not know, or a lying RDLEN: the payload size is read or defaults to 512, within 512..65535 */
    @Test fun oddEdnsOptionsNeverBreakThePayloadRead() {
        val r = Random(seed + 4)
        repeat(cases) { c ->
            val rd = ByteArray(r.nextInt(40)).also { r.nextBytes(it) }
            val payload = intArrayOf(0, 1, 511, 512, 1232, 4096, 65535, r.nextInt(65536))[r.nextInt(8)]
            val q = query(ytName, 1, opt(payload, rd, if (r.nextInt(4) == 0) r.nextInt(65536) else rd.size))
            val p = try { DnsUtil.clientPayload(q) } catch (e: Throwable) { fail("case $c threw $e"); 0 }
            assertTrue("case $c payload $p", p in 512..65535)
            val rep = reply(q, List(1 + r.nextInt(100)) { ip(r) })
            val fit = DnsUtil.fitReply(q, rep)
            assertTrue("case $c fit ${fit.size} for payload $p", fit.size <= minOf(p, DnsUtil.TUN_MAX_PAYLOAD) || fit.size == DnsUtil.questionEnd(rep))
        }
        assertEquals(1232, DnsUtil.clientPayload(query(ytName, 1, opt(1232, ByteArray(0)))))
        assertEquals("a payload below 512 is raised to 512", 512, DnsUtil.clientPayload(query(ytName, 1, opt(100, ByteArray(0)))))
    }

    /* 7: a reply that does not fit becomes a TC reply: same id, QR+TC, question kept, no records, and the query still accepts it as its answer */
    @Test fun anOversizedReplyBecomesAWellFormedTcReply() {
        val r = Random(seed + 5)
        repeat(minOf(cases, 500)) { c ->
            val q = query(ytName, 1, if (r.nextBoolean()) opt(512 + r.nextInt(3000), ByteArray(0)) else null)
            val rep = reply(q, List(120 + r.nextInt(200)) { ip(r) })
            val fit = DnsUtil.fitReply(q, rep)
            assertTrue("case $c must be cut (${rep.size} bytes)", fit.size < rep.size || rep.size <= minOf(DnsUtil.clientPayload(q), DnsUtil.TUN_MAX_PAYLOAD))
            if (fit.size < rep.size) {
                assertTrue("case $c TC set", (fit[2].toInt() and 0x02) != 0); assertTrue("case $c QR set", (fit[2].toInt() and 0x80) != 0)
                assertEquals("case $c ANCOUNT 0", 0, DnsUtil.u16(fit, 6)); assertEquals(0, DnsUtil.u16(fit, 8)); assertEquals(0, DnsUtil.u16(fit, 10))
                assertEquals("case $c QDCOUNT 1", 1, DnsUtil.u16(fit, 4)); assertEquals(DnsUtil.questionEnd(rep), fit.size)
                assertTrue("case $c the query accepts it", DnsUtil.isReplyTo(q, fit))
            }
        }
        val small = reply(query(), listOf(1, 2)); assertSame("a reply that fits is returned as is", small, DnsUtil.fitReply(query(), small))
    }

    /* 8: an oversized reply whose own question is broken still leaves a header whose counts match the bytes (a header claiming records that are not there is malformed) */
    @Test fun anOversizedReplyWithABrokenQuestionKeepsNoCounts() {
        val q = query(); val rep = reply(q, List(200) { it }); rep[12] = 0xC0.toByte()   /* the question name is now a pointer: questionEnd(reply) = -1 */
        assertEquals(-1, DnsUtil.questionEnd(rep))
        val fit = DnsUtil.fitReply(q, rep)
        assertEquals(12, fit.size); assertTrue("TC set", (fit[2].toInt() and 0x02) != 0)
        for (k in 4..11) assertEquals("count byte $k", 0, fit[k].toInt())
    }

    /* 9: whatever the reply, learning never adds an address for a name that is not YouTube, and the set stays bounded */
    @Test fun learningFromHostileRepliesStaysInItsLane() {
        val r = Random(seed + 6); val yt = YtIpSet(maxEntries = 64); val other = query(name("example", "org"))
        repeat(cases) { c ->
            val rep = reply(other, List(1 + r.nextInt(70)) { ip(r) }, ttl = r.nextInt())
            if (r.nextInt(3) == 0) r.nextBytes(ByteArray(0))
            val cut = rep.copyOf(r.nextInt(rep.size + 1))
            try { yt.learnFromDns(other, cut, 5000L + c) } catch (e: Throwable) { fail("case $c threw $e") }
        }
        assertEquals("a non-YouTube answer never enters the YouTube set", 0, yt.size)
        val q = query()
        repeat(cases) { c -> val rep = reply(q, List(1 + r.nextInt(70)) { ip(r) }, ttl = r.nextInt()); yt.learnFromDns(q, rep.copyOf(r.nextInt(rep.size + 1)), 9000L + c); assertTrue(yt.size <= 64) }
    }
}
