package com.ytfocus.app.proxy

import java.io.IOException
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/** RFC 9112 6.3 / 9.6 model of how an origin answer is framed and whether its connection goes back to the pool. */
class Http1ResponseModelTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun f(method: String, status: Int, vararg h: String, v10: Boolean = false) = Http1.responseFraming(method, status, h.toList(), v10)

    @Test fun headAndBodylessStatusesHaveNoBodyWhateverTheHeadersSay() {
        for ((m, s) in listOf("HEAD" to 200, "GET" to 204, "GET" to 304, "GET" to 100, "GET" to 103, "HEAD" to 404)) {
            val a = f(m, s, "Content-Length: 100"); assertTrue("$m $s", a.noBody); assertFalse(a.untilClose)
            val b = f(m, s, "Transfer-Encoding: gzip"); assertTrue("$m $s with a coding the relay cannot read is still no body", b.noBody)
        }
        assertEquals(100L, f("HEAD", 200, "Content-Length: 100").contentLen)   /* a HEAD answer keeps the GET length */
        assertFalse(f("GET", 200, "Content-Length: 0").noBody)
        assertFalse(f("GET", 205, "Content-Length: 0").noBody)
    }
    @Test fun noLengthAndNoChunkingMeansUntilClose() {
        assertTrue(f("GET", 200).untilClose); assertTrue(f("GET", 200, "Content-Type: text/html").untilClose)
        assertFalse(f("GET", 200, "Content-Length: 0").untilClose); assertFalse(f("GET", 200, "Transfer-Encoding: chunked").untilClose)
        assertFalse(f("HEAD", 200).untilClose); assertFalse(f("GET", 304).untilClose)
    }
    @Test fun contentLengthWithConnectionCloseStaysLengthFramedAndIsNotPooled() {
        val a = f("GET", 200, "Content-Length: 12", "Connection: close"); assertEquals(12L, a.contentLen); assertTrue(a.close)
        assertTrue(f("GET", 200, "Content-Length: 12", "Connection: keep-alive, close").close)
        assertTrue(f("GET", 200, "Connection: keep-alive", "content-length: 12", "CONNECTION: Close").close)
        assertFalse(f("GET", 200, "Content-Length: 12", "Connection: keep-alive").close)
        assertFalse(f("GET", 200, "Content-Length: 12", "Connection: closed").close)
    }
    @Test fun http10OriginClosesUnlessItSaysKeepAlive() {
        assertTrue(f("GET", 200, "Content-Length: 2", v10 = true).close)
        assertFalse(f("GET", 200, "Content-Length: 2", "Connection: Keep-Alive", v10 = true).close)
        assertTrue(f("GET", 200, "Content-Length: 2", "Connection: keep-alive, close", v10 = true).close)
    }
    @Test fun transferEncodingIsTheOnlyFramingWhenBothArePresent() {
        val a = f("GET", 200, "Content-Length: 5", "Transfer-Encoding: chunked"); assertTrue(a.chunked); assertNull(a.contentLen); assertFalse(a.untilClose)
        val b = f("GET", 200, "Content-Length: abc", "Transfer-Encoding: chunked"); assertTrue(b.chunked); assertNull(b.contentLen)
    }
    /** RFC 9112 6.1: both fields "ought to be handled as an error": the answer may be delivered by its chunks, but the origin connection must not be reused. */
    @Test fun transferEncodingTogetherWithContentLengthClosesTheOriginConnection() {
        assertTrue(f("GET", 200, "Content-Length: 5", "Transfer-Encoding: chunked").close)
        assertTrue(f("GET", 200, "transfer-encoding: chunked", "content-length: 5, 5").close)
        assertFalse(f("GET", 200, "Transfer-Encoding: chunked").close)
        assertFalse(f("GET", 200, "Content-Length: 5").close)
    }
    @Test fun unsupportedOrAmbiguousFramingIsAnError() {
        for (h in listOf(listOf("Transfer-Encoding: gzip"), listOf("Transfer-Encoding: gzip, chunked"), listOf("Transfer-Encoding: chunked, gzip"), listOf("Transfer-Encoding: xchunked"),
            listOf("Transfer-Encoding: chunked", "Transfer-Encoding: chunked, identity"), listOf("Transfer-Encoding : chunked"), listOf("Content-Length : 5"), listOf("Content-Length: 5", "Content-Length: 6"),
            listOf("Content-Length: +5"), listOf("Content-Length: -5"), listOf("Content-Length: 5x"), listOf("Content-Length:"), listOf("Content-Length: \u00A05")))
            try { Http1.responseFraming("GET", 200, h, false); fail("accepted $h") } catch (e: IOException) { }
    }
    /** RFC 9110 8.6: an invalid length is an unrecoverable framing error for a proxy even on a HEAD answer (502 and close). */
    @Test fun anInvalidContentLengthIsAnErrorEvenWithoutABody() {
        for (m in listOf("HEAD", "GET")) try { Http1.responseFraming(m, if (m == "GET") 304 else 200, listOf("Content-Length: 5, 6"), false); fail("accepted for $m") } catch (e: IOException) { }
    }

    @Test fun seededAnswersAgreeWithTheOracle() {
        val r = Random(0x6E5B); val fails = ArrayList<String>()
        val clv = listOf("0", "7", "7, 7", "7,8", "x", "", "+3", " 9 ")
        val tev = listOf("chunked", "Chunked", "gzip", "gzip, chunked", "chunked, gzip", "identity", "")
        val cov = listOf("close", "keep-alive", "Keep-Alive, close", "upgrade", "x-hop", "")
        repeat(4000) { i ->
            val method = listOf("GET", "GET", "HEAD", "POST")[r.nextInt(4)]; val status = listOf(200, 200, 206, 301, 204, 304, 100, 103, 404, 500)[r.nextInt(10)]; val v10 = r.nextInt(5) == 0
            val h = ArrayList<String>()
            repeat(r.nextInt(3)) { h.add("Content-Length: " + clv[r.nextInt(clv.size)]) }
            repeat(r.nextInt(3)) { h.add(listOf("Transfer-Encoding", "transfer-encoding")[r.nextInt(2)] + ": " + tev[r.nextInt(tev.size)]) }
            repeat(r.nextInt(3)) { h.add("Connection: " + cov[r.nextInt(cov.size)]) }
            h.shuffle(r)
            val noBody = method == "HEAD" || status in 100..199 || status == 204 || status == 304
            val te = h.filter { it.startsWith("Transfer-Encoding:", true) }.flatMap { it.substringAfter(':').split(',') }.map { it.trim() .lowercase() }.filter { it.isNotEmpty() }
            val cls = h.filter { it.startsWith("Content-Length:", true) }.flatMap { it.substringAfter(':').split(',') }.map { it.trim() }
            val clOk = cls.all { it.isNotEmpty() && it.all { c -> c in '0'..'9' } } && cls.distinct().size <= 1
            val chunked = te.lastOrNull() == "chunked"
            val wantErr = (!noBody && te.isNotEmpty() && te != listOf("chunked")) || (!chunked && !clOk)
            val got: Http1.RespFraming? = try { Http1.responseFraming(method, status, h, v10) } catch (e: IOException) { null }
            if (wantErr != (got == null)) { fails.add("case=$i $method $status v10=$v10 $h wantErr=$wantErr"); return@repeat }
            if (got == null) return@repeat
            val conn = h.filter { it.startsWith("Connection:", true) }.flatMap { it.substringAfter(':').split(',') }.map { it.trim().lowercase() }
            val wantClose = "close" in conn || (v10 && "keep-alive" !in conn) || (chunked && cls.isNotEmpty() || chunked && h.any { it.startsWith("Content-Length:", true) })
            val wantLen: Long? = if (chunked || cls.isEmpty()) null else cls[0].toLong()
            if (got.noBody != noBody || got.chunked != chunked || got.contentLen != wantLen || got.close != wantClose) fails.add("case=$i $method $status v10=$v10 $h got(noBody=${got.noBody} chunked=${got.chunked} len=${got.contentLen} close=${got.close}) want(noBody=$noBody chunked=$chunked len=$wantLen close=$wantClose)")
        }
        assertTrue("response framing differs from the oracle in ${fails.size} cases:\n" + fails.take(8).joinToString("\n"), fails.isEmpty())
    }
}
