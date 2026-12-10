package com.ytfocus.app.proxy

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

/**
 * (3) lane/red-5, base a042f15. Property: a response body bigger than Http1.MAX_REWRITE (8 MiB) is never rewritten and never cut: the browser
 * gets exactly the origin bytes, whatever the filter config would have done to a small one. Read at a042f15: the "big-skip" path streams it
 * (Http1 around streamHtml / bufferOk, and Http1HardenTest for the gzip-bomb cap). Prediction: PASS on all, i.e. these are guards that pin the
 * property, not known-RED. If one is RED, say which byte count differed before calling it a bug: it may be a deliberate 502 for a gzip bomb.
 * SYNTHETIC: padding bytes, not YouTube data. Not compiled or run by the author. Needs ~100 MB heap (several 9 MiB arrays).
 */
class OverCapPassThroughRedTest {
    @get:Rule val isolated = IsolatedFilterState()
    @get:Rule val proxyState = ProxyStateRule()

    private val cap = Http1.MAX_REWRITE
    private fun item(t: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"$t"}]}}}"""
    /** JSON with one item the config would remove, padded to [size] bytes. */
    private fun jsonOfSize(size: Int): ByteArray {
        val head = """{"contents":[${item("spam spam")}],"pad":""""
        val tail = "\"}"
        val sb = StringBuilder(size); sb.append(head)
        while (sb.length < size - tail.length) sb.append('x')
        sb.append(tail)
        return sb.toString().toByteArray(Charsets.UTF_8)
    }
    private fun hideSpam() = FilterConfig.update(Config(keywords = listOf("spam")))
    private fun req(path: String) = "GET $path HTTP/1.1\r\nHost: www.youtube.com\r\nAccept-Encoding: gzip\r\n\r\n"

    @Test fun contentLengthBodyOverCapIsIdentical() {
        hideSpam(); val body = jsonOfSize(cap + 1)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/json", body) }.use { o ->
            assertArrayEquals(body, clientBody(o.relay(req("/youtubei/v1/browse"))))
        }
    }
    @Test fun chunkedBodyWithoutLengthOverCapIsIdentical() {
        hideSpam(); val body = jsonOfSize(cap + 4096)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respondChunked(s, "application/json", body) }.use { o ->
            assertArrayEquals(body, clientBody(o.relay(req("/youtubei/v1/browse"))))
        }
    }
    @Test fun twiceTheCapIsIdentical() {
        hideSpam(); val body = jsonOfSize(cap * 2)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/json", body) }.use { o ->
            assertArrayEquals(body, clientBody(o.relay(req("/youtubei/v1/browse"))))
        }
    }
    @Test fun gzipBodyThatInflatesPastTheCapReachesTheBrowserAsOriginSentIt() {
        hideSpam(); val plain = jsonOfSize(cap + 1)
        val gz = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(plain) } }.toByteArray()
        assertTrue("fixture: compressed is small, inflated is over the cap", gz.size < cap && plain.size > cap)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/json", gz, encoding = "gzip") }.use { o ->
            val out = o.relay(req("/youtubei/v1/browse"))
            assertTrue("Content-Encoding kept", String(out, Charsets.ISO_8859_1).substringBefore("\r\n\r\n").contains("Content-Encoding: gzip", true))
            assertArrayEquals(gz, clientBody(out))
        }
    }
    /** control: a small body IS filtered, so the tests above would fail if the filter simply never ran. */
    @Test fun controlSmallBodyIsFiltered() {
        hideSpam(); val body = jsonOfSize(2000)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/json", body) }.use { o ->
            val out = String(clientBody(o.relay(req("/youtubei/v1/browse"))), Charsets.UTF_8)
            assertTrue("small body: item removed ($out)", !out.contains("spam spam"))
        }
    }
}
