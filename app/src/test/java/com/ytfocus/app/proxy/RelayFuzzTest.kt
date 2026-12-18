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
class RelayFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val body: ByteArray)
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
                            val body = ByteArray(len); var got = 0
                            while (got < len) { val r = inp.read(body, got, len - got); if (r < 0) break; got += r }
                            hits.incrementAndGet()
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), body)
                            if (behavior == null) ok(ssl) else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool(trustFake: Boolean = true) = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { if (trustFake) clientCtx.socketFactory else SSLSocketFactory.getDefault() as SSLSocketFactory },
        readTimeoutMs = 600
    )
    private val injected = AtomicInteger()
    private val injecting = HtmlProcessor { h, _, _ -> injected.incrementAndGet(); h.replace("</head>", "<!--INJ--></head>") }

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

    // ---------- valid but unusual responses: page arrives intact, payload injected exactly once ----------
    @Test fun chunkedWithExtensionsAndTrailersIsDechunkedAndInjectedOnce() {
        script.add { s, _ ->
            val a = PAGE.substring(0, 20); val b = PAGE.substring(20, 50); val c = PAGE.substring(50)
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nTransfer-Encoding: chunked\r\n\r\n${a.length.toString(16)};name=val\r\n$a\r\n${b.length.toString(16)}\r\n$b\r\n${c.length.toString(16)};x=\"y;z\"\r\n$c\r\n0\r\nX-Trailer: 1\r\nX-Other: 2\r\n\r\n")
        }
        val o = relay(pool(), get)
        assertWellFormed(o, "chunked"); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals(1, count(o.body, "<!--INJ-->")); assertTrue(o.body.contains("hello"))
        assertNull("trailers are not forwarded as headers", hdr(o, "X-Trailer"))
    }
    @Test fun gzipHtmlIsInjectedOnce() {
        script.add { s, _ -> val z = gz(PAGE.toByteArray()); s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Encoding: gzip\r\nContent-Length: ${z.size}\r\n\r\n".toByteArray() + z); s.outputStream.flush() }
        val o = relay(pool(), get)
        assertWellFormed(o, "gzip"); assertEquals(1, count(o.body, "<!--INJ-->")); assertTrue(o.body.contains("hello"))
    }
    @Test fun gzipCutOffInTheMiddleGoesThroughUntouchedAndIsNotInjected() {
        val z = gz((PAGE + "x".repeat(5000)).toByteArray()); val cut = z.copyOf(z.size / 2)
        script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Encoding: gzip\r\nContent-Length: ${cut.size}\r\n\r\n".toByteArray() + cut); s.outputStream.flush() }
        val o = relay(pool(), get)
        assertWellFormed(o, "cut gzip"); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("gzip", hdr(o, "Content-Encoding")); assertEquals(0, count(o.body, "<!--INJ-->"))
        assertArrayEquals("bytes pass through unchanged", cut, o.body.toByteArray(Charsets.ISO_8859_1))
    }
    @Test fun informationalResponsesBeforeTheFinalOneAreSkipped() {
        script.add { s, _ -> w(s, "HTTP/1.1 103 Early Hints\r\nLink: </a.css>; rel=preload\r\n\r\nHTTP/1.1 100 Continue\r\n\r\n" + htmlResp()) }
        val o = relay(pool(), get)
        assertWellFormed(o, "1xx"); assertEquals("HTTP/1.1 200 OK", o.status); assertEquals(1, count(o.body, "<!--INJ-->"))
        assertNull(hdr(o, "Link"))
    }
    @Test fun anUnsolicited101IsNotSwallowedAsInformational() {
        repeat(2) { script.add { s, _ -> w(s, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n"); Thread.sleep(3000) } }
        val t0 = System.currentTimeMillis(); val o = relay(pool(), get)
        assertTrue("bounded: ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000))
        assertWellFormed(o, "101"); assertEquals("a protocol switch we cannot relay is a 502, not a hang", "HTTP/1.1 502 Bad Gateway", o.status)
    }
    @Test fun headNoContentAndNotModifiedHaveNoBodyAndKeepTheConnectionUsable() {
        val p = pool()
        script.add { s, _ ->
            val i = java.io.BufferedInputStream(s.inputStream)
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 66\r\n\r\n")           // HEAD answer: CL of the GET, no body
            readHead(i)!!; hits.incrementAndGet(); w(s, "HTTP/1.1 204 No Content\r\n\r\n")
            readHead(i)!!; hits.incrementAndGet(); w(s, "HTTP/1.1 304 Not Modified\r\nETag: \"a\"\r\n\r\n")
            readHead(i)!!; hits.incrementAndGet(); w(s, htmlResp())
        }
        val h = relay(p, "HEAD /x HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertEquals("HTTP/1.1 200 OK", h.status); assertEquals("", h.body)
        assertEquals("HEAD keeps the origin's Content-Length", "66", hdr(h, "Content-Length"))
        val n = relay(p, "GET /a HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"); assertEquals("HTTP/1.1 204 No Content", n.status); assertEquals("", n.body)
        val m = relay(p, "GET /b HTTP/1.1\r\nHost: www.youtube.com\r\nIf-None-Match: \"a\"\r\n\r\n"); assertEquals("HTTP/1.1 304 Not Modified", m.status); assertEquals("", m.body)
        val f = relay(p, get); assertWellFormed(f, "after bodiless"); assertEquals(1, count(f.body, "<!--INJ-->"))
        assertEquals("all four on one origin connection", 4, hits.get())
    }
    @Test fun foldedHeadersDoNotLeakIntoOtherHeaders() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Security-Policy: default-src 'self';\r\n script-src 'nonce-abc' 'strict-dynamic';\r\nContent-Type: text/html;\r\n charset=utf-8\r\nX-Long: a\r\n\tb\r\nContent-Length: ${PAGE.length}\r\n\r\n$PAGE")
        }
        val o = relay(pool(), get)
        assertWellFormed(o, "folded"); assertEquals(1, count(o.body, "<!--INJ-->"))
        assertEquals("a folded Content-Type stays one header", "text/html; charset=utf-8", hdr(o, "Content-Type")?.replace(Regex("\\s+"), " "))
        assertFalse("the dropped CSP must not leave its continuation behind", o.text.substringBefore("\r\n\r\n").contains("strict-dynamic"))
    }
    @Test fun twoPipelinedRequestsAreBothAnswered() {
        val out = ByteArrayOutputStream(); val inp = BufferedInputStream((get + get.replace("/feed", "/second")).toByteArray().inputStream())
        val p = pool(); val th = thread { repeat(2) { try { Http1.relay(inp, out, "www.youtube.com", p, injecting) } catch (_: Throwable) {} } }
        th.join(15000); assertFalse(th.isAlive)
        val txt = String(out.toByteArray(), Charsets.ISO_8859_1)
        assertEquals("two complete answers", 2, Regex("HTTP/1.1 200 OK").findAll(txt).count()); assertEquals(2, hits.get())
    }
    @Test fun expect100ContinueIsAnsweredSoTheClientSendsItsBody() {
        val cin = java.io.PipedInputStream(1 shl 16); val cout = java.io.PipedOutputStream(cin)
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(cin), out, "www.youtube.com", pool(), injecting) } catch (e: Throwable) { err = e } }
        cout.write("POST /upload HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 5\r\nExpect: 100-continue\r\n\r\n".toByteArray()); cout.flush()
        val end = System.currentTimeMillis() + 4000
        while (!String(out.toByteArray()).contains("100 Continue") && System.currentTimeMillis() < end) Thread.sleep(20)
        val got100 = String(out.toByteArray()).contains("100 Continue")
        cout.write("hello".toByteArray()); cout.flush()      // a real client sends the body after the 100, or after its own timeout
        th.join(15000); assertFalse(th.isAlive); assertNull(err)
        assertTrue("the proxy must answer 100 Continue before waiting for the body", got100)
        assertTrue(String(out.toByteArray()).contains("HTTP/1.1 200 OK"))
    }

    // ---------- broken origins: clean error or intact answer, bounded, no leak ----------
    @Test fun originResetInTheMiddleOfTheBody() {
        repeat(2) { script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 5000\r\n\r\n<html><head>"); try { s.setSoLinger(true, 0) } catch (_: Exception) {}; s.close() } }
        val o = relay(pool(), get); assertWellFormed(o, "reset"); assertEquals("HTTP/1.1 502 Bad Gateway", o.status); assertEquals(0, count(o.text, "<!--INJ-->"))
    }
    @Test fun originStallsTenSecondsMidBody() {
        repeat(2) { script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 5000\r\n\r\n<html>"); Thread.sleep(10000) } }
        val t0 = System.currentTimeMillis(); val o = relay(pool(), get); val ms = System.currentTimeMillis() - t0
        assertTrue("bounded by the read timeout, took $ms ms", ms < com.ytfocus.app.Slow.ms(10_000)); assertWellFormed(o, "stall"); assertEquals("HTTP/1.1 502 Bad Gateway", o.status)
    }
    @Test fun contentLengthSmallerThanTheRealBodyDoesNotPoisonTheNextRequest() {
        val p = pool()
        script.add { s, _ ->
            val i = java.io.BufferedInputStream(s.inputStream)
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 3\r\n\r\nabcdefGARBAGE")
            readHead(i)!!; hits.incrementAndGet(); w(s, htmlResp())
        }
        val a = relay(p, get); assertWellFormed(a, "short CL"); assertEquals("abc", a.body)
        Thread.sleep(com.ytfocus.app.Slow.ms(200))
        val b = relay(p, post("text=hi"))
        assertWellFormed(b, "after short CL"); assertEquals("a POST after a mis-framed answer still goes through", "HTTP/1.1 200 OK", b.status)
        assertEquals("the POST was sent once", 2, hits.get())
    }
    @Test fun contentLengthLargerThanTheRealBodyEndsCleanly() {
        repeat(2) { script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 900\r\n\r\n$PAGE"); Thread.sleep(3000) } }
        val t0 = System.currentTimeMillis(); val o = relay(pool(), get)
        assertTrue("bounded ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000)); 
        /* the page head is already with the browser when the origin stalls: it cannot get a 502 any more, but the chunked answer must be left unterminated so the browser sees a failed load, not a complete page */
        if (o.status == "HTTP/1.1 502 Bad Gateway") assertWellFormed(o, "long CL")
        else { assertEquals("HTTP/1.1 200 OK", o.status); assertTrue("stalled answer must not be terminated", clientIsChunked(o.bytes) && !o.text.endsWith("0\r\n\r\n")) }
    }
    @Test fun conflictingContentLengthsAreNotTrusted() {
        repeat(2) { script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: 10\r\nContent-Length: 400\r\n\r\n$PAGE"); Thread.sleep(3000) } }
        val t0 = System.currentTimeMillis(); val o = relay(pool(), get)
        assertTrue("bounded", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000)); assertWellFormed(o, "two CL")
        assertEquals("two different Content-Length values are an error, not a guess", "HTTP/1.1 502 Bad Gateway", o.status)
    }
    /* A truncated answer on a response the relay HOLDS for rewriting (a document, text/html) is answered with a closed
       connection. The socket to the origin is then nobody's: it is not reusable and nothing was relayed from it, so it must
       be closed now. This asks the ORIGIN, not the app's descriptor count: an abandoned Socket is only reclaimed when the
       JVM's Cleaner happens to run, so counting /proc/self/fd shows nothing (measured: the pre-fix code passes that test), while
       the peer either sees the close within a moment or never does. HTTP/1.0 keeps the answer off the streamed-head path, so
       the body goes through the buffered read where the early return lives. */
    @Test fun aTruncatedBodyOnAHeldAnswerClosesTheOriginSocketInsteadOfAbandoningIt() {
        val srv = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val sawClose = java.util.concurrent.atomic.AtomicBoolean(false)
        val peerRead = java.util.concurrent.atomic.AtomicReference("not read")
        val origin = thread(isDaemon = true) {
            try {
                val raw = srv.accept()
                val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                ssl.useClientMode = false
                val inp = ssl.inputStream
                var t = 0; var n = 0
                while (n < 20000) { val c = inp.read(); if (c < 0) break; n++; t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
                val o = ssl.outputStream
                o.write("HTTP/1.0 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 1000\r\n\r\nabc".toByteArray()); o.flush()
                /* end OUR side of the body only (so the relay sees the truncation), then keep the socket open and listen:
                   -1 means the relay closed the connection, a timeout means it abandoned the socket to a later GC */
                ssl.shutdownOutput()
                ssl.soTimeout = com.ytfocus.app.Slow.ms(3_000).toInt()
                val r = try { inp.read() } catch (e: java.net.SocketTimeoutException) { -2 }
                peerRead.set(if (r == -1) "EOF" else "read=$r (still open)")
                sawClose.set(r == -1)
                try { ssl.close() } catch (_: Exception) {}
            } catch (_: Exception) {}
        }
        try {
            val p2 = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", srv.localPort) }, sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 10_000)
            val doc10 = "GET /feed HTTP/1.0\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n"
            val out = ByteArrayOutputStream()
            val keep = Http1.relay(BufferedInputStream(doc10.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", p2, injecting)
            assertFalse("a truncated answer is not a keep-alive answer", keep)
            origin.join(com.ytfocus.app.Slow.ms(5_000))
            assertTrue("the origin must see the connection close, not wait for a GC: ${peerRead.get()}", sawClose.get())
        } finally { try { srv.close() } catch (_: Exception) {} }
    }

    @Test fun nothingLeaksAfterManyBrokenOrigins() {
        fun fds() = java.io.File("/proc/self/fd").list()!!.size
        val p = pool()
        val modes = listOf<(SSLSocket, Req) -> Unit>(
            { s, _ -> s.close() },
            { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nabc"); s.close() },
            { s, _ -> w(s, "NOT HTTP\r\n\r\n"); s.close() },
            { s, _ -> w(s, "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\nzz\r\n"); s.close() },
            { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Length: 5000\r\n\r\nx"); try { s.setSoLinger(true, 0) } catch (_: Exception) {}; s.close() })
        relay(p, get); p.clear(); Thread.sleep(300)
        val before = fds()
        repeat(8) { for (m in modes) { script.add(m); script.add(m); relay(p, get) } }
        p.clear(); System.gc(); com.ytfocus.app.Eventually.waitUntil(5_000) { fds() - before <= 6 }
        val after = fds()
        assertTrue("file descriptors before=$before after=$after (40 failed relays)", after - before <= 6)
    }
}
