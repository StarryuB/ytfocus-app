package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Failure injection against the buffered HTTP/1.1 relay: a fake TLS origin misbehaves in one way per
 * connection. What the user sees must be a complete HTTP answer (the real one, or a clean 502 page)
 * within a bounded time, a non-idempotent request must never be sent twice, and the next request must work.
 */
class WsSseStreamingOracleTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val body: ByteArray, val inp: java.io.InputStream? = null, val len: Int = 0, val head: String = "")
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val hits = AtomicInteger()
    private val script = ConcurrentLinkedQueue<(SSLSocket, Req) -> Unit>()
    @Volatile private var running = true

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san")
        val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val srv = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        val cli = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        return srv to cli
    }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun ok(s: SSLSocket, text: String = "ok", keep: Boolean = true) {
        val o = s.outputStream
        o.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${text.length}\r\n${if (keep) "" else "Connection: close\r\n"}\r\n$text".toByteArray()); o.flush()
    }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        val behavior = script.poll()
                        while (true) {
                            val head = readHead(inp) ?: break
                            val line = head.substringBefore("\r\n")
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                            val big = len > 4 * 1024 * 1024; val body = ByteArray(if (big) 0 else len); var got = 0
                            while (!big && got < len) { val r = inp.read(body, got, len - got); if (r < 0) break; got += r }
                            hits.incrementAndGet()
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), body, if (big) inp else null, len, head)
                            if (behavior == null) ok(ssl) else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool(trustFake: Boolean = true, rt: Int = 600) = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { if (trustFake) clientCtx.socketFactory else SSLSocketFactory.getDefault() as SSLSocketFactory },
        readTimeoutMs = rt
    )
    private val injected = AtomicInteger()
    private val injecting = HtmlProcessor { h, _, _ -> injected.incrementAndGet(); h.replace("</head>", "<!--INJ--></head>").replace("CARDMARK", "CARDREWRITTEN") }

    private class Out(val bytes: ByteArray, val ms: Long, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        val body get() = String(clientBody(bytes), Charsets.ISO_8859_1)
    }
    private fun relay(pool: OriginPool, req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), System.currentTimeMillis() - t0, err)
    }
    private val get = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun post(body: String) = "POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"


    private val PAGE = "<!doctype html><html><head><title>t</title></head><body>hello</body></html>"
    private fun count(s: String, n: String) = s.windowed(n.length).count { it == n }
    private fun hdr(o: Out, name: String): String? = o.text.substringBefore("\r\n\r\n").split("\r\n").drop(1).firstOrNull { it.startsWith("$name:", true) }?.substringAfter(':')?.trim()
    /** A complete answer: either a clean 502 page, or a status line plus a body exactly as long as its Content-Length. */
    private fun assertWellFormed(o: Out, what: String) {
        assertTrue("$what: well-formed status line, got '${o.status.take(60)}'", Regex("HTTP/1\\.1 [1-5]\\d\\d( .*)?").matches(o.status))
        if (!clientIsChunked(o.bytes)) {
        val cl = hdr(o, "Content-Length")?.toIntOrNull()
        assertNotNull("$what: Content-Length present", cl)
        assertEquals("$what: body length equals Content-Length", cl, o.body.toByteArray(Charsets.ISO_8859_1).size)
        }
        assertNull("$what: relay must not throw", o.threw)
    }
    private fun w(s: SSLSocket, text: String) { s.outputStream.write(text.toByteArray(Charsets.ISO_8859_1)); s.outputStream.flush() }
    private fun htmlResp(extra: String = "", body: String = PAGE) = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n${extra}Content-Length: ${body.toByteArray().size}\r\n\r\n$body"
    private fun gz(b: ByteArray) = java.io.ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(b) } }.toByteArray()

    // ---- ws-sse-streaming-oracle: added tests. NOT COMPILED, NOT RUN. ----
    /* Oracle (RFC 9110 / 9112): for a response the filter has no business touching (not text/html, not youtubei JSON) the browser must get the origin's status line, every
       end-to-end header line (name, value, order, duplicates), and the body bytes unchanged, whatever the framing (Content-Length, chunked, close-delimited), the
       Content-Encoding (gzip, br, zstd, identity), the status (200, 206, 301, 304, 4xx, 5xx) and the method (HEAD sends no body). Hop-by-hop framing headers and Alt-Svc are ours to change. */
    private val ptCtypes = listOf("video/mp4", "application/octet-stream", "text/css", "text/event-stream", "image/png", "text/plain", "application/javascript", "application/x-protobuf", "font/woff2", "text/xml", "application/x-ndjson")
    private val ptReasons = mapOf(200 to "OK", 206 to "Partial Content", 301 to "Moved Permanently", 304 to "Not Modified", 403 to "Forbidden", 404 to "Not Found", 500 to "Internal Server Error")
    private fun ptBody(r: java.util.Random): ByteArray {
        val n = when (r.nextInt(20)) { 0 -> 0; 1 -> 70_000 + r.nextInt(2000); else -> r.nextInt(3000) }
        val b = ByteArray(n).also { r.nextBytes(it) }
        val marks = listOf("</head>", "<head>", "CARDMARK", "\"gridRenderer\"", "\r\n\r\n", "0\r\n\r\n")
        repeat(r.nextInt(4)) { if (n > 20) { val m = marks[r.nextInt(marks.size)].toByteArray(); val at = r.nextInt(n - m.size.coerceAtMost(n - 1)); System.arraycopy(m, 0, b, at, minOf(m.size, n - at)) } }
        return b
    }
    private fun ptChunked(r: java.util.Random, b: ByteArray): ByteArray {
        val o = ByteArrayOutputStream(); var p = 0
        while (p < b.size) {
            val n = 1 + r.nextInt(minOf(b.size - p, 700))
            o.write((Integer.toHexString(n) + (if (r.nextInt(5) == 0) ";x=1" else "") + "\r\n").toByteArray()); o.write(b, p, n); o.write("\r\n".toByteArray()); p += n
        }
        o.write(("0\r\n" + (if (r.nextInt(4) == 0) "X-Trailer: t\r\n" else "") + "\r\n").toByteArray())
        return o.toByteArray()
    }
    private fun ptParse(o: Out): Triple<String, List<String>, ByteArray> {
        val head = o.text.substringBefore("\r\n\r\n").split("\r\n")
        return Triple(head[0], head.drop(1), clientBody(o.bytes))
    }
    private val ptHop = setOf("connection", "keep-alive", "transfer-encoding", "content-length", "trailer", "proxy-connection", "upgrade", "alt-svc")

    @Test fun seededByteForBytePassThroughOfEverythingThatIsNotHtmlOrYoutubeiJson() {
        val r = java.util.Random(20261207L)
        val n = minOf(com.ytfocus.app.FuzzSize.cases(), 600)
        repeat(n) { i ->
            val isHead = r.nextInt(10) == 0
            val code = if (isHead) 200 else listOf(200, 200, 200, 200, 206, 404, 500, 301, 304, 403)[r.nextInt(10)]
            val noBody = isHead || code == 304
            val ctype = ptCtypes[r.nextInt(ptCtypes.size)]
            val enc = listOf(null, "gzip", "br", "zstd", "identity")[r.nextInt(5)]
            val framing = if (noBody) 0 else r.nextInt(3)
            val body = if (noBody) ByteArray(0) else ptBody(r)
            val hs = mutableListOf("Content-Type: $ctype")
            if (enc != null) hs.add("Content-Encoding: $enc")
            val extras = listOf("ETag: \"v$i\"", "Accept-Ranges: bytes", "Cache-Control: private, max-age=${r.nextInt(999)}", "Vary: Origin", "Set-Cookie: a=1; Path=/", "Set-Cookie: b=2; Path=/; HttpOnly", "X-Dup: one", "X-Dup: two",
                "Content-Security-Policy: default-src 'none'", "Content-Disposition: attachment; filename=\"f$i.bin\"", "Last-Modified: Wed, 21 Oct 2026 07:28:00 GMT", "Location: /next$i")
            for (e in extras) if (r.nextInt(3) == 0) hs.add(e)
            if (code == 206) hs.add("Content-Range: bytes 0-${maxOf(0, body.size - 1)}/${body.size + 100}")
            val originCl: Int? = if (noBody) (if (r.nextBoolean()) r.nextInt(5000) else null) else null
            val payload: ByteArray
            val hdrLines = hs.toMutableList()
            when (framing) {
                0 -> { if (!noBody) hdrLines.add("Content-Length: ${body.size}") else if (originCl != null) hdrLines.add("Content-Length: $originCl"); payload = body }
                1 -> { hdrLines.add("Transfer-Encoding: chunked"); payload = ptChunked(r, body) }
                else -> { hdrLines.add("Connection: close"); payload = body }
            }
            val bytes = ("HTTP/1.1 $code ${ptReasons[code]}\r\n" + hdrLines.joinToString("") { "$it\r\n" } + "\r\n").toByteArray(Charsets.ISO_8859_1) + payload
            script.add { s, _ -> s.outputStream.write(bytes); s.outputStream.flush() }
            val method = if (isHead) "HEAD" else "GET"
            val req = "$method /asset$i HTTP/1.1\r\nHost: www.youtube.com\r\n" + (if (r.nextInt(4) == 0) "Range: bytes=0-99\r\n" else "") + (if (r.nextInt(3) == 0) "Sec-Fetch-Dest: video\r\n" else "") + "Accept-Encoding: br\r\n\r\n"
            val o = relay(pool(rt = 5000), req)
            val what = "case $i $method $code $ctype enc=$enc framing=$framing"
            assertNull("$what: relay must not throw", o.threw)
            val (status, got, gotBody) = ptParse(o)
            assertEquals("$what: status line", "HTTP/1.1 $code ${ptReasons[code]}", status)
            assertEquals("$what: end-to-end headers", hs.filter { it.substringBefore(':').lowercase() !in ptHop }, got.filter { it.substringBefore(':').lowercase() !in ptHop })
            assertFalse("$what: no invented Content-Encoding", enc == null && got.any { it.startsWith("Content-Encoding", true) })
            assertArrayEquals("$what: body bytes", body, gotBody)
            if (!noBody && framing == 0) assertEquals("$what: Content-Length", body.size.toString(), got.firstOrNull { it.startsWith("Content-Length:", true) }?.substringAfter(':')?.trim())
            if (noBody && originCl != null) assertEquals("$what: the origin's own Content-Length on HEAD/304", originCl.toString(), got.firstOrNull { it.startsWith("Content-Length:", true) }?.substringAfter(':')?.trim())
            if (noBody) assertTrue("$what: nothing after the head", gotBody.isEmpty())
        }
        assertEquals("no page marker was ever injected into a pass-through body", 0, injected.get())
    }

    private class Cap : java.io.OutputStream() {
        private val b = ByteArrayOutputStream()
        @Synchronized override fun write(x: Int) { b.write(x) }
        @Synchronized override fun write(x: ByteArray, off: Int, len: Int) { b.write(x, off, len) }
        @Synchronized fun text(): String = String(b.toByteArray(), Charsets.ISO_8859_1)
    }

    @Test fun anEventStreamReachesTheBrowserWhileTheOriginIsStillOpen() {
        for (variant in listOf("chunked", "close")) {
            val latch = java.util.concurrent.CountDownLatch(1)
            script.add { s, _ ->
                val o = s.outputStream
                if (variant == "chunked") {
                    o.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nTransfer-Encoding: chunked\r\n\r\n8\r\nevent-1\n\r\n".toByteArray()); o.flush()
                    latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
                    o.write("8\r\nevent-2\n\r\n0\r\n\r\n".toByteArray()); o.flush()
                } else {
                    o.write("HTTP/1.1 200 OK\r\nContent-Type: text/event-stream\r\nConnection: close\r\n\r\nevent-1\n".toByteArray()); o.flush()
                    latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
                    o.write("event-2\n".toByteArray()); o.flush()
                }
            }
            val cap = Cap()
            val req = "GET /sse/$variant HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
            val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), cap, "www.youtube.com", pool(rt = 8000), injecting) } catch (_: Throwable) {} }
            val t0 = System.currentTimeMillis()
            while (!cap.text().contains("event-1") && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(5000)) Thread.sleep(20)
            val early = cap.text().contains("event-1")
            latch.countDown()
            th.join(15_000)
            assertTrue("$variant: the first event must reach the browser before the origin finishes", early)
            assertFalse(th.isAlive)
            assertTrue("$variant: and the second after it", cap.text().contains("event-2"))
        }
    }

    @Test fun anHtmlPageInAnEncodingWeCannotReadOrAPartialOneIsNeitherInjectedNorChanged() {
        val raw = byteArrayOf(0x1b, 0x2a, 0x00, 0x7f) + "</head>BR".toByteArray() + byteArrayOf(0x01, 0x02)
        for (enc in listOf("br", "zstd")) {
            script.add { s, _ -> s.outputStream.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: $enc\r\nContent-Length: ${raw.size}\r\n\r\n").toByteArray() + raw); s.outputStream.flush() }
            val o = relay(pool(rt = 3000), get)
            val (st, hs, b) = ptParse(o)
            assertTrue("$enc: 200, got $st", st.startsWith("HTTP/1.1 200"))
            assertArrayEquals("$enc: bytes untouched", raw, b)
            assertTrue("$enc: Content-Encoding kept", hs.any { it.equals("Content-Encoding: $enc", true) })
            assertFalse("$enc: not relabelled identity", hs.any { it.equals("Content-Encoding: identity", true) })
        }
        val part = "<html><head></head><body>x</body></html>".toByteArray()
        script.add { s, _ -> s.outputStream.write(("HTTP/1.1 206 Partial Content\r\nContent-Type: text/html\r\nContent-Range: bytes 0-${part.size - 1}/${part.size + 50}\r\nContent-Length: ${part.size}\r\n\r\n").toByteArray() + part); s.outputStream.flush() }
        val o = relay(pool(rt = 3000), "GET /p HTTP/1.1\r\nHost: www.youtube.com\r\nRange: bytes=0-39\r\n\r\n")
        val (st, hs, b) = ptParse(o)
        assertTrue(st, st.startsWith("HTTP/1.1 206"))
        assertArrayEquals("206 page untouched", part, b)
        assertTrue(hs.any { it.startsWith("Content-Range: bytes 0-", true) })
        assertEquals("nothing was injected", 0, injected.get())
    }

    @Test fun aWebSocketUpgradeIsRefusedWith501AndNeverReachesTheOrigin() {
        val o = relay(pool(rt = 2000), "GET /ws HTTP/1.1\r\nHost: www.youtube.com\r\nConnection: Upgrade\r\nUpgrade: websocket\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nSec-WebSocket-Version: 13\r\n\r\n")
        assertTrue("got '${o.status}'", o.status.startsWith("HTTP/1.1 501"))
        assertEquals(0, hits.get())
    }

    private fun okEcho(sink: java.util.concurrent.CopyOnWriteArrayList<String>) = { s: SSLSocket, r: Req -> sink.add(r.head.lowercase()); ok(s) }

    @Test fun conditionalValidatorsAreDroppedForPagesAndKeptForSubresources() {
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        script.add(okEcho(seen)); script.add(okEcho(seen))
        relay(pool(rt = 3000), "GET /watch HTTP/1.1\r\nHost: www.youtube.com\r\nIf-None-Match: \"a\"\r\nIf-Modified-Since: Wed, 21 Oct 2026 07:28:00 GMT\r\n\r\n")
        relay(pool(rt = 3000), "GET /s.js HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: script\r\nIf-None-Match: \"a\"\r\n\r\n")
        assertEquals(2, seen.size)
        assertFalse("a page revalidation is unconditional (the filter state may have changed)", seen[0].contains("if-none-match") || seen[0].contains("if-modified-since"))
        assertTrue("a script keeps its validator", seen[1].contains("if-none-match"))
    }

    /* ---- RED: RFC 9110 13.1.5 and 13.1.1/13.1.4 ---- */

    @Test fun rangeNeverLosesItsIfRangeGuard() {
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        repeat(2) { script.add(okEcho(seen)) }
        relay(pool(rt = 3000), "GET /asset HTTP/1.1\r\nHost: www.youtube.com\r\nRange: bytes=100-199\r\nIf-Range: \"abc\"\r\n\r\n")
        relay(pool(rt = 3000), "GET /asset HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: video\r\nRange: bytes=100-199\r\nIf-Range: \"abc\"\r\n\r\n")
        assertEquals(2, seen.size)
        for ((i, h) in seen.withIndex()) {
            val hasRange = h.contains("\r\nrange:"); val hasGuard = h.contains("\r\nif-range:")
            assertEquals("request $i: a Range that reaches the origin keeps its If-Range (else a changed file is spliced into the old one): range=$hasRange if-range=$hasGuard", hasRange, hasGuard)
        }
        assertTrue("a subresource request is forwarded as it came", seen[1].contains("\r\nrange:") && seen[1].contains("\r\nif-range:"))
    }

    @Test fun preconditionsOnAnUnsafeMethodReachTheOrigin() {
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        script.add(okEcho(seen))
        relay(pool(rt = 3000), "POST /youtubei/v1/x HTTP/1.1\r\nHost: www.youtube.com\r\nIf-Match: \"abc\"\r\nIf-Unmodified-Since: Wed, 21 Oct 2026 07:28:00 GMT\r\nContent-Length: 2\r\n\r\n{}")
        assertEquals(1, seen.size)
        assertTrue("If-Match guards a state change (RFC 9110 13.1.1): never dropped on POST", seen[0].contains("\r\nif-match:"))
        assertTrue("If-Unmodified-Since too (13.1.4)", seen[0].contains("\r\nif-unmodified-since:"))
    }
}
