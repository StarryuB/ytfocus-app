package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/proxy-dns: reply size vs the client's EDNS0 payload and the tun's packet size (TC), reply validation, SERVFAIL/REFUSED fallback. Pure. */
class DnsEdgeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun name(n: String) = n.split('.').flatMap { l -> listOf(l.length.toByte()) + l.toByteArray().toList() } + 0.toByte()
    /** a one-question query; [udp] > 0 adds an EDNS0 OPT record advertising that payload size */
    private fun query(n: String = "www.example.com", type: Int = 1, udp: Int = 0, id: Int = 0x1234): ByteArray {
        val b = ArrayList<Byte>()
        fun u16(v: Int) { b.add((v shr 8).toByte()); b.add(v.toByte()) }
        u16(id); u16(0x0100); u16(1); u16(0); u16(0); u16(if (udp > 0) 1 else 0)
        b.addAll(name(n)); u16(type); u16(1)
        if (udp > 0) { b.add(0); u16(41); u16(udp); u16(0); u16(0); u16(0) }
        return b.toByteArray()
    }
    /** a reply to [q] with [answers] A records (16 bytes each, compressed name) */
    private fun reply(q: ByteArray, answers: Int, rcode: Int = 0, tc: Boolean = false, id: Int = -1, pad: Int = 0): ByteArray {
        val end = DnsUtil.questionEnd(q)
        val b = ArrayList<Byte>(); for (i in 0 until end) b.add(q[i])
        b[2] = (0x81 or (if (tc) 0x02 else 0)).toByte(); b[3] = (0x80 or rcode).toByte()
        b[6] = (answers shr 8).toByte(); b[7] = answers.toByte(); b[8] = 0; b[9] = 0; b[10] = 0; b[11] = 0
        if (id >= 0) { b[0] = (id shr 8).toByte(); b[1] = id.toByte() }
        repeat(answers) { i -> b.addAll(listOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 1, 0x2C, 0, 4, 1, 2, 3, (i and 0xFF).toByte())) }
        repeat(pad) { b.add(0) }
        return b.toByteArray()
    }

    /* ---- client payload size ---- */
    @Test fun clientWithoutEdnsGets512() = assertEquals(512, DnsUtil.clientPayload(query()))
    @Test fun clientPayloadIsTheOptSize() { assertEquals(4096, DnsUtil.clientPayload(query(udp = 4096))); assertEquals(1232, DnsUtil.clientPayload(query(udp = 1232))) }
    @Test fun optSizeBelow512CountsAs512AndGarbageDoesNotThrow() {
        assertEquals(512, DnsUtil.clientPayload(query(udp = 100)))
        val q = query(udp = 4096); for (cut in 0..q.size) DnsUtil.clientPayload(q.copyOf(cut))
    }

    /* ---- fitReply: a reply the client cannot take (its own limit) or the tun cannot carry (DF set, MTU 1500) becomes a TC reply ---- */
    @Test fun smallReplyIsReturnedAsIs() { val q = query(); val r = reply(q, 3); assertSame(r, DnsUtil.fitReply(q, r)) }
    @Test fun replyOver512ToAClientWithoutEdnsIsCutAndMarkedTruncated() {
        val q = query(); val r = reply(q, 40)   /* 33 + 640 bytes */
        val t = DnsUtil.fitReply(q, r)
        assertTrue("TC set", (t[2].toInt() and 0x02) != 0); assertTrue("QR kept", (t[2].toInt() and 0x80) != 0)
        assertEquals("no answers", 0, DnsUtil.u16(t, 6)); assertEquals("same id", DnsUtil.u16(q, 0), DnsUtil.u16(t, 0))
        assertEquals("header + question only", DnsUtil.questionEnd(q), t.size)
    }
    @Test fun replyOverTheTunLimitIsTruncatedEvenWhenTheClientAdvertised4096() {
        val q = query(udp = 4096); val r = reply(q, 150)   /* ~2400 bytes: fits the client, not a 1500 byte packet with DF */
        val t = DnsUtil.fitReply(q, r); assertTrue((t[2].toInt() and 0x02) != 0); assertTrue(t.size <= 1472)
    }
    @Test fun replyThatFitsBothLimitsWithEdnsIsKept() { val q = query(udp = 4096); val r = reply(q, 60); assertTrue(r.size in 513..1472); assertSame(r, DnsUtil.fitReply(q, r)) }
    @Test fun upstreamTcBitIsKeptSoTheClientRetriesOverTcp() {
        val q = query(); val r = reply(q, 10, tc = true); val t = DnsUtil.fitReply(q, r)
        assertTrue((t[2].toInt() and 0x02) != 0); assertEquals(DnsUtil.u16(q, 0), DnsUtil.u16(t, 0))
    }
    @Test fun unparsableReplyNeverThrows() { val q = query(); for (n in 0..40) DnsUtil.fitReply(q, ByteArray(n)); DnsUtil.fitReply(ByteArray(3), ByteArray(900)) }

    /* ---- isReplyTo: txid alone let any datagram that guessed 16 bits (or echoed the query) through ---- */
    @Test fun matchingReplyIsAccepted() { val q = query(); val r = reply(q, 1); assertTrue(DnsUtil.isReplyTo(q, r, r.size)) }
    @Test fun wrongTxidIsRejected() { val q = query(); assertFalse(DnsUtil.isReplyTo(q, reply(q, 1, id = 0x4321), reply(q, 1).size)) }
    @Test fun aQueryEchoedBackIsNotAReply() = assertFalse(DnsUtil.isReplyTo(query(), query(), query().size))
    @Test fun replyToAnotherQuestionWithTheSameTxidIsRejected() { val q = query("a.example.com"); val other = reply(query("b.example.com"), 1); assertFalse(DnsUtil.isReplyTo(q, other, other.size)) }
    @Test fun caseOfTheNameDoesNotMatter() { val q = query("www.example.com"); val r = reply(query("WWW.Example.COM"), 1); assertTrue(DnsUtil.isReplyTo(q, r, r.size)) }
    @Test fun lengthLimitsWhatIsLookedAt() { val q = query(); val r = reply(q, 1); assertFalse(DnsUtil.isReplyTo(q, r, 11)); assertFalse(DnsUtil.isReplyTo(q, r, DnsUtil.questionEnd(q) - 1)) }

    /* ---- DnsUpstream: SERVFAIL / REFUSED from one server is not an answer while another may have one ---- */
    private val q0 = query()
    private fun up(vararg fixed: String, system: List<String> = emptyList()) = DnsUpstream(fixed.toList(), systemServers = { system })
    @Test fun servfailFromTheFirstServerFallsBackToTheSecond() {
        val good = reply(q0, 1); val bad = reply(q0, 0, rcode = 2)
        val r = up("8.8.8.8", "1.1.1.1").resolve(q0) { s, _ -> if (s == "8.8.8.8") bad else good }
        assertSame(good, r)
    }
    @Test fun refusedFallsBackToTheNetworkResolverToo() {
        val good = reply(q0, 1); val bad = reply(q0, 0, rcode = 5)
        val r = up("8.8.8.8", "1.1.1.1", system = listOf("10.0.0.1")).resolve(q0) { s, _ -> if (s == "10.0.0.1") good else bad }
        assertSame(good, r)
    }
    @Test fun nxdomainIsAnAnswerAndStopsTheSearch() {
        val nx = reply(q0, 0, rcode = 3); var asked = 0
        val r = up("8.8.8.8", "1.1.1.1").resolve(q0) { _, _ -> asked++; nx }
        assertSame(nx, r); assertEquals(1, asked)
    }
    @Test fun ifEveryoneFailsTheFirstFailureIsReturnedNotATimeout() {
        val b1 = reply(q0, 0, rcode = 2); val b2 = reply(q0, 0, rcode = 5)
        val r = up("8.8.8.8", "1.1.1.1").resolve(q0) { s, _ -> if (s == "8.8.8.8") b1 else b2 }
        assertSame("the client sees SERVFAIL, not silence", b1, r)
    }
    @Test fun aServfailingServerIsNotRememberedAsPreferred() {
        val good = reply(q0, 1); val bad = reply(q0, 0, rcode = 2); val u = up("8.8.8.8", "1.1.1.1"); val order = ArrayList<String>()
        u.resolve(q0) { s, _ -> order.add(s); if (s == "8.8.8.8") bad else good }   /* 1.1.1.1 answered: preferred */
        order.clear(); u.resolve(q0) { s, _ -> order.add(s); good }
        assertEquals(listOf("1.1.1.1"), order)
    }
    @Test fun timedLookupAlsoSkipsAServfailAndKeepsItWhenNothingElseAnswers() {
        val good = reply(q0, 1); val bad = reply(q0, 0, rcode = 2)
        assertSame(good, up("8.8.8.8", "1.1.1.1").resolveTimed(q0) { s, _, _ -> if (s == "8.8.8.8") bad else good })
        assertSame(bad, up("8.8.8.8", "1.1.1.1").resolveTimed(q0) { s, _, _ -> if (s == "8.8.8.8") bad else null })
    }
}
