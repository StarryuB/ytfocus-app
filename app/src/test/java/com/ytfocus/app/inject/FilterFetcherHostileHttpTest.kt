package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * lane/fuzz-verifier. HttpFilterFetcher against a hostile local HTTP server (127.0.0.1, SYNTHETIC). Written, NOT compiled, NOT run (gradle paused).
 * Expected values DERIVED BY READING HttpFilterFetcher and the JDK HttpURLConnection (follows at most 20 redirects, never http<->https; a fixed
 * Content-Length is honoured; malformed or short chunked/length bodies throw IOException). Goal: Fail (or a body no larger than the cap), no throw,
 * return in bounded time, stop reading after MAX_BYTES + 1. NOT measured: heap use (only the bytes the server managed to send).
 * Needs about 12 s for the stalled-server test (readTimeout is 10 s).
 */
class FilterFetcherHostileHttpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Srv(val handler: (Socket, String, Int) -> Unit) {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val hits = AtomicInteger()
        val port get() = ss.localPort
        init {
            val t = Thread {
                try {
                    while (true) {
                        val s = ss.accept(); val n = hits.incrementAndGet()
                        Thread {
                            try {
                                s.soTimeout = 30_000
                                val head = ByteArrayOutputStream(); val inp = s.getInputStream(); var last4 = 0
                                while (true) { val b = inp.read(); if (b < 0) break; head.write(b); last4 = (last4 shl 8) or b; if (last4 == 0x0D0A0D0A) break }
                                val path = String(head.toByteArray(), Charsets.ISO_8859_1).lineSequence().first().split(" ").getOrElse(1) { "/" }
                                handler(s, path, n)
                            } catch (_: Throwable) { } finally { try { s.close() } catch (_: Throwable) { } }
                        }.also { it.isDaemon = true }.start()
                    }
                } catch (_: Throwable) { }
            }
            t.isDaemon = true; t.start()
        }
        fun url(p: String = "/filters.json") = "http://127.0.0.1:$port$p"
        fun close() { try { ss.close() } catch (_: Throwable) { } }
    }
    private fun Socket.w(s: String) { getOutputStream().write(s.toByteArray(Charsets.ISO_8859_1)); getOutputStream().flush() }
    private fun Socket.w(b: ByteArray) { getOutputStream().write(b); getOutputStream().flush() }
    private fun <T> withSrv(h: (Socket, String, Int) -> Unit, f: (Srv) -> T): T { val s = Srv(h); try { return f(s) } finally { s.close() } }
    private fun timed(label: String, minMs: Long, maxMs: Long, f: () -> Unit) {
        val t0 = System.nanoTime(); f(); val ms = (System.nanoTime() - t0) / 1_000_000
        /* maxMs is a hang detector, not a speed test: on a loaded runner the fetch is slower without being wrong */
        val hi = com.ytfocus.app.Slow.ms(maxMs)
        assertTrue("$label took $ms ms, expected $minMs..$hi", ms in minMs..hi)
    }
    private fun ok200(len: Int, extra: String = "") = "HTTP/1.1 200 OK\r\nContent-Length: $len\r\n${extra}Connection: close\r\n\r\n"
    private val json = "{\"schema\":1,\"version\":3}"

    // ---------------- redirects
    @Test fun redirectLoopFailsAfterBoundedHops() = withSrv({ s, _, _ -> s.w("HTTP/1.1 302 Found\r\nLocation: /filters.json\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") }) { srv ->
        timed("redirect loop", 0, 20_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) }
        assertTrue("server hit ${srv.hits.get()} times", srv.hits.get() <= 25)
    }
    @Test fun aHundredDistinctRedirectsFail() = withSrv({ s, p, _ ->
        val n = p.removePrefix("/r").toIntOrNull() ?: 0
        s.w("HTTP/1.1 301 Moved\r\nLocation: /r${n + 1}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n")
    }) { srv ->
        timed("redirect chain", 0, 20_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url("/r0"), null)) }
        assertTrue("server hit ${srv.hits.get()} times", srv.hits.get() <= 25)
    }
    @Test fun redirectToHttpsFileOrFtpIsNotFollowed() {
        for (loc in listOf("https://127.0.0.1:1/x", "file:///etc/passwd", "ftp://127.0.0.1/x", "jar:file:///x!/y", "//127.0.0.1:1/x")) {
            withSrv({ s, _, _ -> s.w("HTTP/1.1 302 Found\r\nLocation: $loc\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") }) { srv ->
                assertSame(loc, FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null))
            }
        }
    }
    @Test fun redirectToAnotherHttpHostIsFollowed_pin() {
        /* the signature, not the transport, is what protects the list; production URLs are https and the JDK refuses an https->http redirect */
        withSrv({ s, _, _ -> val b = json.toByteArray(); s.w(ok200(b.size)); s.w(b) }) { target ->
            withSrv({ s, _, _ -> s.w("HTTP/1.1 302 Found\r\nLocation: ${target.url()}\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") }) { srv ->
                val r = HttpFilterFetcher().get(srv.url(), null); assertTrue(r is FilterFetcher.R.Ok); assertEquals(json, (r as FilterFetcher.R.Ok).body)
            }
        }
    }
    @Test fun redirectWithoutLocationOrWithGarbageLocationFails() {
        for (h in listOf("", "Location: \r\n", "Location: ::::\r\n", "Location: http://\r\n", "Location: " + "a".repeat(100_000) + "\r\n")) withSrv({ s, _, _ -> s.w("HTTP/1.1 302 Found\r\n${h}Content-Length: 0\r\nConnection: close\r\n\r\n") }) { srv ->
            timed("bad Location", 0, 15_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) }
        }
    }

    // ---------------- body size and Content-Length
    @Test fun contentLengthSmallerThanTheBodyDeliversNoMoreThanContentLength() = withSrv({ s, _, _ -> s.w(ok200(10)); s.w(ByteArray(2_000_000) { 'a'.code.toByte() }) }) { srv ->
        val r = HttpFilterFetcher().get(srv.url(), null)
        if (r is FilterFetcher.R.Ok) assertTrue("body ${r.body.length}", r.body.length <= 10) else assertSame(FilterFetcher.R.Fail, r)
    }
    @Test fun contentLengthLargerThanTheBodyFails() {
        for (cl in listOf("100", "5000000", "1000000000000", "9223372036854775807")) withSrv({ s, _, _ -> s.w(ok200(0).replace("Content-Length: 0", "Content-Length: $cl")); s.w(json) }) { srv ->
            assertSame(cl, FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null))
        }
    }
    @Test fun badContentLengthHeadersWithAnOversizeBodyFail() {
        for (cl in listOf("abc", "-5", "", "1e9", "0x10", "99999999999999999999999")) withSrv({ s, _, _ ->
            s.w("HTTP/1.1 200 OK\r\nContent-Length: $cl\r\nConnection: close\r\n\r\n"); s.w(ByteArray(FilterList.MAX_BYTES + 500_000) { 'a'.code.toByte() })
        }) { srv -> timed("CL=$cl", 0, 20_000) { assertSame("Content-Length: $cl", FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) } }
    }
    @Test fun twoConflictingContentLengthHeadersNeverThrow() = withSrv({ s, _, _ -> s.w("HTTP/1.1 200 OK\r\nContent-Length: 5\r\nContent-Length: 2000000\r\nConnection: close\r\n\r\n"); s.w(ByteArray(2_000_000) { 'a'.code.toByte() }) }) { srv ->
        val r = HttpFilterFetcher().get(srv.url(), null)
        if (r is FilterFetcher.R.Ok) assertTrue(r.body.length <= FilterList.MAX_BYTES)
    }
    @Test fun noContentLengthEndlessBodyStopsAtTheCap() {
        val sent = AtomicLong()
        withSrv({ s, _, _ -> s.w("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n"); val c = ByteArray(65_536) { 'a'.code.toByte() }; while (true) { s.w(c); sent.addAndGet(c.size.toLong()) } }) { srv ->
            timed("endless body", 0, 20_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) }
        }
        Thread.sleep(com.ytfocus.app.Slow.ms(500)); assertTrue("server managed to send ${sent.get()} bytes before the client closed", sent.get() < 64L * 1024 * 1024)
    }
    @Test fun invalidUtf8AndNulBodiesFail() {
        for (b in listOf(byteArrayOf(0xC3.toByte()), byteArrayOf(0xFF.toByte(), 0xFE.toByte()), "{\"a\":\"".toByteArray() + byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()) + "\"}".toByteArray())) withSrv({ s, _, _ -> s.w(ok200(b.size)); s.w(b) }) { srv ->
            assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null))   // strict decode: lone surrogate encoded as CESU-8 bytes is malformed UTF-8
        }
    }

    // ---------------- chunked
    private fun chunked(body: String) = "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n$body"
    @Test fun wellFormedChunkedBodyIsAccepted_regression() = withSrv({ s, _, _ -> s.w(chunked("${json.length.toString(16)}\r\n$json\r\n0\r\n\r\n")) }) { srv ->
        val r = HttpFilterFetcher().get(srv.url(), null); assertTrue(r is FilterFetcher.R.Ok); assertEquals(json, (r as FilterFetcher.R.Ok).body)
    }
    @Test fun brokenChunkedBodiesFail() {
        val bodies = mapOf("bad hex" to "ZZ\r\n$json\r\n0\r\n\r\n", "negative size" to "-1\r\n$json\r\n0\r\n\r\n", "size beyond data then close" to "100\r\n$json", "no size line" to json,
            "huge size" to "FFFFFFFFFFFFFFFF\r\n$json\r\n0\r\n\r\n", "size line 2 MiB of hex" to "1".repeat(2 shl 20) + "\r\n", "missing CRLF after chunk" to "${json.length.toString(16)}\r\n${json}XX0\r\n\r\n", "empty" to "")
        for ((name, b) in bodies) withSrv({ s, _, _ -> s.w(chunked(b)) }) { srv ->
            var r: FilterFetcher.R? = null
            timed("chunked $name", 0, 20_000) { r = HttpFilterFetcher().get(srv.url(), null) }
            assertTrue("$name gave $r", r is FilterFetcher.R.Fail || (r is FilterFetcher.R.Ok && (r as FilterFetcher.R.Ok).body == json))   // derived: JDK throws IOException on malformed chunks
        }
    }
    @Test fun endlessChunkedBodyStopsAtTheCap() {
        val sent = AtomicLong()
        withSrv({ s, _, _ -> s.w("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\nConnection: close\r\n\r\n"); val c = "2000\r\n".toByteArray() + ByteArray(0x2000) { 'a'.code.toByte() } + "\r\n".toByteArray()
            while (true) { s.w(c); sent.addAndGet(c.size.toLong()) } }) { srv ->
            timed("endless chunked", 0, 20_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) }
        }
        Thread.sleep(com.ytfocus.app.Slow.ms(500)); assertTrue("server managed to send ${sent.get()} bytes", sent.get() < 64L * 1024 * 1024)
    }
    @Test fun manyTinyChunksAndHugeChunkExtensionsDoNotHangOrThrow() {
        withSrv({ s, _, _ -> s.w(chunked("1\r\na\r\n".repeat(200_000) + "0\r\n\r\n")) }) { srv -> timed("200k one-byte chunks", 0, 20_000) { HttpFilterFetcher().get(srv.url(), null) } }
        withSrv({ s, _, _ -> s.w(chunked("5;" + "x=y;".repeat(500_000) + "\r\nhello\r\n0\r\n\r\n")) }) { srv -> timed("2 MiB chunk extension", 0, 20_000) { HttpFilterFetcher().get(srv.url(), null) } }
    }

    // ---------------- timeouts and 304
    @Test fun aServerThatNeverAnswersFailsAfterTheReadTimeout() = withSrv({ s, _, _ -> Thread.sleep(40_000) }) { srv ->
        timed("silent server", 5_000, 25_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null)) }   // derived: readTimeout = 10 s
    }
    @Test fun aNotModifiedAnswerWithoutIfNoneMatchIsNotTrusted() = withSrv({ s, _, _ -> s.w("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") }) { srv ->
        /* RED by reading: get() maps any 304 to NotModified, even when no ETag was sent (a 304 without a conditional request is a protocol error). */
        assertSame(FilterFetcher.R.Fail, HttpFilterFetcher().get(srv.url(), null))
        assertSame("with an ETag a 304 is the normal answer", FilterFetcher.R.NotModified, HttpFilterFetcher().get(srv.url(), "\"e\""))
    }
    @Test fun unexpectedStatusCodesFail() {
        for (code in listOf(100, 201, 204, 206, 300, 307, 400, 401, 403, 404, 429, 500, 503)) withSrv({ s, _, _ -> s.w("HTTP/1.1 $code X\r\nContent-Length: ${json.length}\r\nConnection: close\r\n\r\n$json") }) { srv ->
            val r = HttpFilterFetcher().get(srv.url(), null); assertTrue("$code gave $r", r is FilterFetcher.R.Fail)
        }
    }
    @Test fun garbageResponsesFail() {
        for ((gi, g) in listOf("", "\r\n\r\n", "HTTP/1.1\r\n\r\n", "HTTP/1.1 abc OK\r\n\r\n", "\u0000".repeat(4096), "HTTP/1.1 200 OK\r\n" + "X: y\r\n".repeat(200_000) + "\r\n$json", "HTTP/1.1 200 OK\r\nbadheader\r\n\r\n$json").withIndex()) withSrv({ s, _, _ -> s.w(g) }) { srv ->
            timed("garbage ${g.take(10)}", 0, 20_000) {
                val r = HttpFilterFetcher().get(srv.url(), null)
                if (gi < 5) assertSame("garbage #$gi has no valid 200 answer: must be Fail", FilterFetcher.R.Fail, r)   // the last two are tolerated as Ok
            }   // must not throw; the result may be Fail or (for the last two) Ok
        }
    }

    // ---------------- the .sig request
    private fun sigServer(sigHandler: (Socket) -> Unit) = Srv { s, p, _ -> if (p.endsWith(".sig")) sigHandler(s) else { val b = json.toByteArray(); s.w(ok200(b.size)); s.w(b) } }
    @Test fun anOversizeOrInvalidOrRedirectingSigIsDroppedNotFatal() {
        val sigs = mapOf<String, (Socket) -> Unit>(
            "1 MiB" to { s: Socket -> s.w(ok200(1 shl 20)); s.w(ByteArray(1 shl 20) { 'A'.code.toByte() }) },
            "4097 bytes" to { s: Socket -> s.w(ok200(4097)); s.w(ByteArray(4097) { 'A'.code.toByte() }) },
            "endless" to { s: Socket -> s.w("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n"); val c = ByteArray(8192) { 'A'.code.toByte() }; while (true) s.w(c) },
            "invalid utf8" to { s: Socket -> s.w(ok200(2)); s.w(byteArrayOf(0xC3.toByte(), 0x28)) },
            "redirect loop" to { s: Socket -> s.w("HTTP/1.1 302 Found\r\nLocation: /filters.json.sig\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") },
            "404" to { s: Socket -> s.w("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n") },
            "short body" to { s: Socket -> s.w(ok200(100)); s.w("abc") })
        for ((name, h) in sigs) { val srv = sigServer(h); try {
            var r: FilterFetcher.R? = null; timed("sig $name", 0, 25_000) { r = HttpFilterFetcher().get(srv.url(), null) }
            assertTrue("$name gave $r", r is FilterFetcher.R.Ok && (r as FilterFetcher.R.Ok).sig == null)
        } finally { srv.close() } }
    }
    @Test fun aSigOfExactly4096BytesIsKept_pin() {
        val srv = sigServer { s -> s.w(ok200(4096)); s.w(ByteArray(4096) { 'A'.code.toByte() }) }
        try { val r = HttpFilterFetcher().get(srv.url(), null); assertEquals(4096, ((r as FilterFetcher.R.Ok).sig ?: "").length) } finally { srv.close() }
    }

    // ---------------- total deadline (slow drip): needs HttpFilterFetcher(totalTimeoutMs), added by the fix commit
    @Test fun aSlowDripThatNeverTripsTheReadTimeoutFailsAtTheTotalDeadline() = withSrv({ s, _, _ ->
        s.w(ok200(100_000)); while (true) { s.w("a"); Thread.sleep(1_000) }
    }) { srv ->
        /* RED by reading: readTimeout (10 s) restarts on every byte, so 1 byte per second keeps get() alive for 100000 s and Filters.refresh keeps inFlight = true forever. */
        timed("drip", 2_000, 15_000) { assertSame(FilterFetcher.R.Fail, HttpFilterFetcher(totalTimeoutMs = 3_000).get(srv.url(), null)) }
    }
    @Test fun aSlowDripOnTheSigRequestIsDroppedAtTheDeadline() {
        val srv = sigServer { s -> s.w(ok200(4000)); while (true) { s.w("A"); Thread.sleep(1_000) } }
        try { timed("sig drip", 2_000, 15_000) { val r = HttpFilterFetcher(totalTimeoutMs = 3_000).get(srv.url(), null); assertTrue("$r", r is FilterFetcher.R.Fail || (r is FilterFetcher.R.Ok && r.sig == null)) } } finally { srv.close() }
    }
}
