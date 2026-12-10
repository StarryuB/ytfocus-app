package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/fuzz-packets-r5, DNS reply matching. SYNTHETIC packets, pure JVM. Written, NOT yet run.
 * RED: DnsUtil.isReplyTo does not exist yet; the upstream reader (YtVpnService.dnsQueryOne) accepted any datagram with the same
 * transaction id: a reflected query (QR=0) or a reply for another question was handed to the client as the answer.
 */
class DnsReplyMatchTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun name(vararg labels: String): ByteArray {
        var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(); return o + byteArrayOf(0)
    }
    private fun msg(id: Int, flags: Int, qd: Int, nm: ByteArray, type: Int, an: Int = 0): ByteArray =
        byteArrayOf((id shr 8).toByte(), id.toByte(), (flags shr 8).toByte(), flags.toByte(), 0, qd.toByte(), 0, an.toByte(), 0, 0, 0, 0) +
            (if (qd > 0) nm + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1) else ByteArray(0))
    private val q = msg(0x1234, 0x0100, 1, name("www", "example", "com"), 1)

    @Test fun genuineReplyIsAccepted() {
        assertTrue(DnsUtil.isReplyTo(q, msg(0x1234, 0x8180, 1, name("www", "example", "com"), 1, an = 1)))
        assertTrue("NXDOMAIN keeps the question", DnsUtil.isReplyTo(q, msg(0x1234, 0x8183, 1, name("www", "example", "com"), 1)))
        assertTrue("SERVFAIL keeps the question", DnsUtil.isReplyTo(q, msg(0x1234, 0x8182, 1, name("www", "example", "com"), 1)))
    }
    @Test fun case0x20RandomisedQuestionIsAccepted() {
        assertTrue(DnsUtil.isReplyTo(msg(0x1234, 0x0100, 1, name("wWw", "eXample", "COM"), 1), msg(0x1234, 0x8180, 1, name("www", "example", "com"), 1)))
    }
    @Test fun reflectedQueryIsRejected() {
        assertFalse(DnsUtil.isReplyTo(q, q.copyOf()))
    }
    @Test fun replyForAnotherQuestionIsRejected() {
        assertFalse(DnsUtil.isReplyTo(q, msg(0x1234, 0x8180, 1, name("evil", "example", "com"), 1)))
        assertFalse("same name, other type", DnsUtil.isReplyTo(q, msg(0x1234, 0x8180, 1, name("www", "example", "com"), 28)))
    }
    @Test fun otherTransactionIdIsRejected() {
        assertFalse(DnsUtil.isReplyTo(q, msg(0x1235, 0x8180, 1, name("www", "example", "com"), 1)))
    }
    @Test fun formerrWithoutQuestionIsAcceptedButAnEmptySuccessIsNot() {
        assertTrue(DnsUtil.isReplyTo(q, msg(0x1234, 0x8181, 0, ByteArray(0), 0)))
        assertFalse(DnsUtil.isReplyTo(q, msg(0x1234, 0x8180, 0, ByteArray(0), 0)))
    }
    @Test fun shortOrCutReplyIsRejectedAndNothingThrows() {
        val good = msg(0x1234, 0x8180, 1, name("www", "example", "com"), 1)
        for (n in 0..good.size - 1) assertFalse("cut at $n", DnsUtil.isReplyTo(q, good.copyOf(n)))
        val rnd = java.util.Random(7)
        repeat(3000) { val b = ByteArray(rnd.nextInt(60)); rnd.nextBytes(b); if (b.size > 1) { b[0] = 0x12; b[1] = 0x34 }; DnsUtil.isReplyTo(q, b); DnsUtil.isReplyTo(b, b) }
    }
    @Test fun lengthParameterLimitsTheBytesThatAreRead() {
        val good = msg(0x1234, 0x8180, 1, name("www", "example", "com"), 1)
        assertFalse(DnsUtil.isReplyTo(q, good + ByteArray(100), 20))
        assertTrue(DnsUtil.isReplyTo(q, good + ByteArray(100), good.size))
    }

    // existing behaviour worth pinning: the HTTPS/SVCB filter (ECH keys, ipv4hint) answers locally and never forwards
    @Test fun httpsAndSvcbQueriesAreAnsweredLocallyWithNodataForAnyNameCaseAndEdns() {
        for (t in listOf(64, 65)) for (nm in listOf(name("www", "youtube", "com"), name("YouTube", "COM"), name("rr3---sn-abc", "googlevideo", "com"), name("example", "org"))) {
            val query = msg(0xBEEF, 0x0120, 1, nm, t) + byteArrayOf(0, 0, 0x29, 0x10, 0, 0, 0, 0, 0, 0, 0)   // trailing OPT bytes
            val r = DnsUtil.nodataFor(query)
            assertNotNull("type $t", r)
            assertEquals(0xBEEF, DnsUtil.u16(r!!, 0)); assertEquals(0x8180, DnsUtil.u16(r, 2)); assertEquals(1, DnsUtil.u16(r, 4))
            for (k in 6..11) assertEquals(0, r[k].toInt())
            assertEquals("cut right after the question", 12 + nm.size + 4, r.size)
        }
    }
}
