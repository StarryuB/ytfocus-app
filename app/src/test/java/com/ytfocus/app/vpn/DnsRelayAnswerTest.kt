package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * The DNS relay's answer path when the upstream says nothing. A dead or unreachable upstream used to produce a SERVFAIL for
 * the browser and no log line at all, which made "the browser has no DNS" look identical to "the query never reached the app"
 * in logcat. These tests pin both halves: the answer the client gets, and the fact that the tun loop reports the silent case.
 */
class DnsRelayAnswerTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun query(name: String, qtype: Int = 1, id: Int = 0x1234): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        out.write(byteArrayOf((id shr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 0))
        for (l in name.split('.')) { out.write(l.length); out.write(l.toByteArray()) }
        out.write(0); out.write(byteArrayOf(0, qtype.toByte(), 0, 1))
        return out.toByteArray()
    }
    private fun rcode(r: ByteArray?) = if (r == null || r.size < 4) -1 else r[3].toInt() and 0x0F

    @Test fun anUpstreamAnswerIsFittedAndNotReportedAsSilent() {
        val q = query("example.com")
        val a = q.copyOf().also { it[2] = 0x81.toByte(); it[3] = 0x80.toByte() }
        val ans = dnsAnswerFor(q, a)
        assertArrayEquals("the answer goes back as it came", a, ans.reply)
        assertFalse("the upstream did answer", ans.upstreamSilent)
    }

    @Test fun aSilentUpstreamStillGetsSERVFAILAndIsReported() {
        val q = query("example.com")
        val ans = dnsAnswerFor(q, null)
        assertEquals("the browser is answered at once, it does not hang", 2, rcode(ans.reply))
        assertEquals("and the transaction id is the query's", q[0], ans.reply!![0])
        assertTrue("the log line has something to report", ans.upstreamSilent)
    }

    @Test fun aQueryTooShortToAnswerIsDroppedAndReported() {
        val ans = dnsAnswerFor(byteArrayOf(0x12, 0x34, 0x01), null)
        assertNull("no DNS message can be built from three bytes", ans.reply)
        assertTrue(ans.upstreamSilent)
    }

    @Test fun theTunLoopReportsASilentUpstreamOnBothPaths() {
        val src = listOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
            .map(::File).first { it.exists() }.readText()
        assertTrue("the UDP answer path uses dnsAnswerFor", src.contains("dnsAnswerFor(query, raw)"))
        assertTrue("and logs the silent case", src.contains("if (answer.upstreamSilent) logDnsFail("))
        assertTrue("the TCP path logs it too", src.contains("logDnsFail(\"no upstream answer (tcp)\")"))
    }
}
