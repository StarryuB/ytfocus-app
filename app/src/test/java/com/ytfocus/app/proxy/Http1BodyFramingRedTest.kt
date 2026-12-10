package com.ytfocus.app.proxy

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.HtmlProcessor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread

/**
 * lane/red9 (read at lane/rc-1.39-r12-premerge). Response framing and encodings in Http1.relay: Transfer-Encoding stacking, chunk extensions, trailers,
 * Content-Length lies, gzip bombs (buffered JSON path and head-first HTML stream path), many-member gzip, stacked Content-Encoding.
 * Needs FakeTlsOrigin.kt (lane red-5) in the same package. Predictions are from READING code; NOT compiled, NOT run, no SHA. SYNTHETIC data.
 * Caps at the read ref: MAX_REWRITE (HTML) 6 MiB, MAX_REWRITE_JSON 4 MiB, MAX_BODY 64 MiB, TAIL_CAP 4 MiB, HEAD_SCAN_CAP 1 MiB.
 * Each test says [RED] / [guard] / [DECISION] (RED only if you want that property; my reading of the RFC or of the product intent is given).
 */
class Http1BodyFramingRedTest {
    @get:Rule val isolated = IsolatedFilterState()
    @get:Rule val proxyState = ProxyStateRule()

    private fun raw(s: SSLS, status: String, headers: List<String>, body: ByteArray) {
        val o = s.outputStream
        o.write((status + "\r\n" + headers.joinToString("") { "$it\r\n" } + "\r\n").toByteArray(Charsets.ISO_8859_1)); o.write(body); o.flush()
    }
    private fun get(path: String = "/youtubei/v1/browse", extra: String = "") = "GET $path HTTP/1.1\r\nHost: www.youtube.com\r\nAccept-Encoding: gzip\r\n$extra\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)
    private fun statusOf(out: ByteArray) = text(out).substringBefore("\r\n")
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    /** gzip of [n] copies of [byte] without holding n bytes. */
    private fun gzRepeat(byte: Int, n: Long, prefix: ByteArray = ByteArray(0)): ByteArray {
        val o = ByteArrayOutputStream(); val g = GZIPOutputStream(o); g.write(prefix)
        val blk = ByteArray(1 shl 20) { byte.toByte() }; var left = n
        while (left > 0) { val k = minOf(left, blk.size.toLong()).toInt(); g.write(blk, 0, k); left -= k }
        g.close(); return o.toByteArray()
    }
    /** Runs Http1.relay against the origin with a sink that only counts (so a huge answer does not need heap). Returns (bytes seen by the browser, head text, ms, thrown). */
    private class Run(val total: Long, val head: String, val ms: Long, val threw: Throwable?)
    private fun relayCount(o: FakeTlsOrigin, req: String, limitMs: Long = 60_000): Run {
        var total = 0L; val head = ByteArrayOutputStream(); var err: Throwable? = null
        val sink = object : OutputStream() {
            override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
            override fun write(b: ByteArray, off: Int, len: Int) { if (head.size() < 8192) head.write(b, off, minOf(len, 8192 - head.size())); total += len }
        }
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), sink, "www.youtube.com", o.pool(), HtmlProcessor { h, _, _ -> h }) } catch (e: Throwable) { err = e } }
        th.join(limitMs)
        assertFalse("relay must end within $limitMs ms (a hung thread)", th.isAlive)
        return Run(total, text(head.toByteArray()), System.currentTimeMillis() - t0, err)
    }
    private fun relayBytes(o: FakeTlsOrigin, req: String) = o.relay(req, 60_000)

    // ---------- Transfer-Encoding on the RESPONSE
    // The request side is strict (exactly one "chunked"). The response side is `header(respHeaders,"transfer-encoding")?.contains("chunked")`: FIRST line only, substring match.

    /** [RED] two TE lines, "chunked" on the second: header() returns the first line only, so the body is not de-chunked and goes out close-delimited WITH its chunk framing. Expected: "hello" (or a clean 502). */
    @Test fun chunkedOnASecondTransferEncodingLineIsStillChunked() {
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: identity", "Transfer-Encoding: chunked", "Connection: close"), "5\r\nhello\r\n0\r\n\r\n".toByteArray()) }.use { o ->
            val out = relayBytes(o, get("/x.txt"))
            val body = text(clientBody(out))
            assertTrue("browser got: ${body.take(60).replace("\r\n", "|")} / ${statusOf(out)}", body == "hello" || statusOf(out).contains("502"))
        }
    }
    /** [RED] "xchunked" is not "chunked": unknown coding on a response = close-delimited raw bytes (RFC 9112 6.3 point 8), so the browser must get the raw framing, not a de-chunked body. */
    @Test fun anUnknownCodingThatContainsTheWordChunkedIsNotDeChunked() {
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: xchunked", "Connection: close"), "5\r\nhello\r\n0\r\n\r\n".toByteArray()) }.use { o ->
            val out = relayBytes(o, get("/x.txt"))
            val body = text(clientBody(out))
            assertTrue("a de-chunked 'hello' means the substring matched: ${body.take(40).replace("\r\n", "|")}", body != "hello")
        }
    }
    /** [guard] Transfer-Encoding wins over Content-Length (the relay's own comment, RFC 9112 6.3). A lying CL=3 must not cut the chunked body. */
    @Test fun transferEncodingBeatsAContentLength() {
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: chunked", "Content-Length: 3"), "5\r\nhello\r\n0\r\n\r\n".toByteArray()) }.use { o ->
            assertEquals("hello", text(clientBody(relayBytes(o, get("/x.txt")))))
        }
    }

    // ---------- chunk extensions and trailers
    /** [guard] ordinary extensions, a quoted ';' inside an extension, and an extension on the last chunk. */
    @Test fun chunkExtensionsAreIgnored() {
        val body = "5;a=b;c=\"d;e\"\r\nhello\r\n6 ; x=y\r\n world\r\n0;done=1\r\n\r\n"
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: chunked"), body.toByteArray()) }.use { o ->
            assertEquals("hello world", text(clientBody(relayBytes(o, get("/x.txt")))))
        }
    }
    /** [guard] a 60 KB extension is under the 64 KB line cap; a 70 KB one is over it: a clean 502 (or a closed connection), never a hang and never a half page. */
    @Test fun hugeChunkExtensionIsBoundedAndNeverAHalfPage() {
        for (ext in listOf(60_000, 70_000)) {
            val body = "5;" + "e".repeat(ext) + "\r\nhello\r\n0\r\n\r\n"
            FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: chunked"), body.toByteArray()) }.use { o ->
                val out = relayBytes(o, get("/x.txt")); val b = text(clientBody(out))
                /* over the line cap the head is already with the client (streamed): the relay closes WITHOUT the final 0-chunk, so the browser sees a failed load, not a finished half page */
                /* the BODY part only: a head with no body can itself end in "0\r\n\r\n" (a header value such as max-age=0) and was read as the end chunk */
                val ended = text(out).substringAfter("\r\n\r\n", "").endsWith("0\r\n\r\n")
                assertTrue("ext=$ext: whole page, a 502, or a stream cut without its end chunk; got ${statusOf(out)} / ${b.take(20)}", b == "hello" || statusOf(out).contains("502") || out.isEmpty() || !ended)
            }
        }
    }
    /** [DECISION, RED by reading] chunk size with more than 15 hex digits (RFC allows leading zeros): HEX_SIZE {1,15} refuses it => a legal answer becomes a 502. Rare in practice; flip if you accept that. */
    @Test fun aChunkSizeWithManyLeadingZerosIsAccepted() {
        val body = "0000000000000000005\r\nhello\r\n0\r\n\r\n"
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: chunked"), body.toByteArray()) }.use { o ->
            assertEquals("hello", text(clientBody(relayBytes(o, get("/x.txt")))))
        }
    }
    /** [DECISION, RED by reading] 150 trailer lines after a COMPLETE body: ChunkedIn.read uses readHeaders() with MAX_HEADERS=100 => BadRequest => the finished page turns into a 502. */
    @Test fun manyTrailersDoNotTurnACompleteBodyIntoAnError() {
        val trailers = (1..150).joinToString("") { "X-T$it: v\r\n" }
        val body = "5\r\nhello\r\n0\r\n$trailers\r\n"
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Transfer-Encoding: chunked", "Trailer: X-T1"), body.toByteArray()) }.use { o ->
            assertEquals("hello", text(clientBody(relayBytes(o, get("/x.txt")))))
        }
    }

    // ---------- Content-Length lies
    /** [guard] the origin sends MORE than Content-Length in the same write ("5" then bytes that look like a next response). The next request on a FRESH pool must not see them, and this answer is "hello". */
    @Test fun bytesAfterTheContentLengthAreNeverServedAsAnswerOrPoisonThePool() {
        val smuggled = "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nEVIL"
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/plain", "Content-Length: 5"), ("hello" + smuggled).toByteArray()) }.use { o ->
            val pool = o.pool(); val outs = ArrayList<String>()
            repeat(2) {
                val out = ByteArrayOutputStream()
                Http1.relay(BufferedInputStream(get("/x.txt").toByteArray().inputStream()), out, "www.youtube.com", pool, HtmlProcessor { h, _, _ -> h })
                outs += text(clientBody(out.toByteArray()))
            }
            assertEquals(listOf("hello", "hello"), outs)
        }
    }

    // ---------- gzip: bombs, many members, stacked encodings
    private val jsonHead = """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"spam"}]}}}],"pad":""""
    /** [guard] buffered JSON path: 256 MiB of zeros in a ~250 KB gzip. Decode stops at MAX_REWRITE_JSON (4 MiB, "decompressed body too large"), the ORIGINAL gzip bytes go out untouched, fast. (1 GiB takes the same path; not used only because building it takes seconds.) */
    @Test fun gzipBombInJsonPassesThroughUntouchedAndFast() {
        FilterConfig.update(Config(keywords = listOf("spam")))
        val bomb = gzRepeat(0x78, 256L shl 20, jsonHead.toByteArray())
        assertTrue("fixture: small compressed", bomb.size < 2 * 1024 * 1024)
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: application/json", "Content-Encoding: gzip", "Content-Length: ${bomb.size}"), bomb) }.use { o ->
            val out = relayBytes(o, get())
            assertArrayEquals("the browser gets exactly the origin's gzip bytes", bomb, clientBody(out))
            assertTrue(text(out).substringBefore("\r\n\r\n").contains("Content-Encoding: gzip", true))
        }
    }
    /** [DECISION, RED by reading] head-first HTML stream path: streamHtml wraps the body in MultiMemberGzipIn(tee) with NO max (default Long.MAX_VALUE). Past TAIL_CAP the rest is "streamed unrewritten" but still DECODED, so a 128 MiB-of-'a' page in a ~130 KB gzip reaches the browser as 128 MiB. Held memory is bounded (TailBudget), the amplification and the thread time are not. Property I propose (ĐX): the browser never receives more than MAX_BODY (64 MiB) from one answer. */
    @Test(timeout = 180_000) fun gzipBombInAnHtmlPageIsNotAmplifiedToTheBrowser() {
        val page = "<!doctype html><html><head></head><body>".toByteArray()
        val bomb = gzRepeat('a'.code, 128L shl 20, page)
        assertTrue("fixture: small compressed", bomb.size < 1024 * 1024)
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: text/html; charset=utf-8", "Content-Encoding: gzip", "Content-Length: ${bomb.size}"), bomb) }.use { o ->
            val r = relayCount(o, get("/", "Sec-Fetch-Dest: document\r\n"), 120_000)
            assertNull(r.threw)
            assertTrue("(bound MAX_BODY + 256 KiB for head and chunk framing) browser received ${r.total} bytes from a ${bomb.size}-byte answer in ${r.ms} ms", r.total <= Http1.MAX_BODY + 256 * 1024)   /* decoded cap MAX_BODY, plus the head and the chunk framing */
        }
    }
    /** [guard] 4 MiB of concatenated EMPTY gzip members (about 200k members, each allocates and ends an Inflater): bounded time, whatever the outcome (rewritten, passthrough or 502). */
    @Test fun manyEmptyGzipMembersCannotHoldTheThreadLong() {
        val member = gz(ByteArray(0))
        val n = (4 * 1024 * 1024) / member.size
        val all = ByteArrayOutputStream().also { o -> repeat(n) { o.write(member) } }.toByteArray()
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: application/json", "Content-Encoding: gzip", "Content-Length: ${all.size}"), all) }.use { o ->
            val r = relayCount(o, get(), 60_000)
            assertTrue("took ${r.ms} ms for ${all.size} bytes of members", r.ms < com.ytfocus.app.Slow.ms(20_000))
        }
    }
    /** [guard] Content-Encoding the relay does not decode ("gzip, gzip", "gzip, br", "x-gzip", "GZIP " handled by lowercase/trim) goes through byte for byte with its header. */
    @Test fun stackedOrUnknownContentEncodingGoesThroughUntouched() {
        FilterConfig.update(Config(keywords = listOf("spam")))
        val inner = gz("""{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"spam"}]}}}]}""".toByteArray())
        for (enc in listOf("gzip, gzip", "gzip, br", "x-gzip", "br")) {
            val body = if (enc == "gzip, gzip") gz(inner) else inner
            FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: application/json", "Content-Encoding: $enc", "Content-Length: ${body.size}"), body) }.use { o ->
                val out = relayBytes(o, get())
                assertArrayEquals("encoding '$enc'", body, clientBody(out))
            }
        }
    }
    /** [guard] a gzip whose trailer ISIZE lies small (claims 10 bytes, really 200 KB of JSON): decode must still obey the cap, charge what it really decodes, and return a complete valid answer (filtered or untouched). */
    @Test fun aLyingIsizeDoesNotBypassTheCapOrTruncate() {
        FilterConfig.update(Config(keywords = listOf("spam")))
        val json = (jsonHead + "y".repeat(200_000) + "\"}").toByteArray()
        val g = gz(json); val n = g.size
        g[n - 4] = 10; g[n - 3] = 0; g[n - 2] = 0; g[n - 1] = 0   // ISIZE = 10; CRC still right, so the member is "wrong size": relay must treat it as corrupt = passthrough, not a half answer
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: application/json", "Content-Encoding: gzip", "Content-Length: ${g.size}"), g) }.use { o ->
            val out = relayBytes(o, get())
            assertArrayEquals("untouched origin bytes (corrupt member => passthrough)", g, clientBody(out))
        }
    }

    /** [new, boundary] JSON whose decoded size is MAX_REWRITE_JSON + 1: over the rewrite cap, so the origin's gzip bytes go out untouched (and complete). The 256 MiB bomb above only covers "far over". */
    @Test fun jsonOneByteOverTheRewriteCapPassesThroughUntouched() {
        FilterConfig.update(Config(keywords = listOf("spam")))
        val head = jsonHead.toByteArray()
        val tail = "\"}".toByteArray()
        val padLen = Http1.MAX_REWRITE_JSON + 1 - head.size - tail.size
        val json = head + ByteArray(padLen) { 'y'.code.toByte() } + tail
        assertEquals("fixture: decoded size", Http1.MAX_REWRITE_JSON + 1, json.size)
        val g = gz(json)
        FakeTlsOrigin { s, _, _ -> raw(s, "HTTP/1.1 200 OK", listOf("Content-Type: application/json", "Content-Encoding: gzip", "Content-Length: ${g.size}"), g) }.use { o ->
            val out = relayBytes(o, get())
            assertArrayEquals("the browser gets exactly the origin's gzip bytes", g, clientBody(out))
        }
    }
}
private typealias SSLS = javax.net.ssl.SSLSocket
