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
class OriginErrorsTest {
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

    // ---- origin-errors ----
    private fun relayWith(pool: OriginPool, req: String, limits: Http1.Limits): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, injecting, limits) } catch (e: Throwable) { err = e } }
        th.join(40_000)
        assertFalse("relay must end", th.isAlive)
        return Out(out.toByteArray(), System.currentTimeMillis() - t0, err)
    }

    @Test fun originThatDripsItsResponseHeadOneByteAtATimeIsCutByATotalDeadline() {
        /* each read is well inside the 600 ms socket timeout, so only a TOTAL deadline on the response head can end this; the head would take ~12 s */
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\nX-Drip: ")
            try { repeat(40) { Thread.sleep(300); w(s, "a") } } catch (_: Exception) { return@add }
            w(s, "\r\n\r\nok")
        }
        val o = relayWith(pool(rt = 600), get, Http1.Limits(headMs = 1500))
        assertNull(o.threw)
        assertTrue("the dripping head must be cut within a few seconds, took ${o.ms} ms", o.ms < com.ytfocus.app.Slow.ms(6_000))
    }

    @Test fun originHeadThatArrivesInTimeIsNotCut_regression() {
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\n")
            Thread.sleep(400)
            w(s, "Content-Length: 2\r\n\r\nok")
        }
        val o = relayWith(pool(rt = 2000), get, Http1.Limits(headMs = 3000))   /* test-reliability3: was rt = 600 against a 400 ms server pause: a 200 ms scheduling delay turned a regression test red */
        assertWellFormed(o, "slow but in time")
        assertEquals("ok", o.body)
    }

    // ---- slow-drip streamed body (lane/slow-drip-total-cap-model) ----

    @Test fun originThatDripsAStreamedSubresourceBodyIsCutAtTheTotalStreamDeadline() {
        /* application/javascript with a Content-Length is not a rewrite candidate: it streams through the 32 KB loop.
           One byte per 400 ms lands well inside the 600 ms per-read timeout, so today nothing bounds this body:
           the drip below runs ~24 s and the MITM session is held the whole time (64 of these refuse every new
           MITM connection; see SlowGuards.STREAM_TOTAL_MS). The relay must cut it at the total stream deadline. */
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/javascript\r\nContent-Length: 60\r\n\r\n")
            try { repeat(60) { Thread.sleep(400); w(s, "a") } } catch (_: Exception) { return@add }
        }
        val o = relayWith(pool(rt = 600), get, Http1.Limits(streamMs = 1_500))
        val bodyStart = o.text.indexOf("\r\n\r\n")
        val got = if (bodyStart >= 0) o.bytes.size - (bodyStart + 4) else 0
        assertTrue("a streamed subresource dripping one byte per read timeout must be cut at the total stream deadline; it ran ${o.ms} ms and got $got/60 B (threw ${o.threw})", o.ms < com.ytfocus.app.Slow.ms(8_000) && got < 60)
    }

        @Test fun aBigFastStreamIsNotCutByTheStreamDeadline_regression() {
        /* a legitimate big subresource (a few MB of script/wasm) arrives fast: 8 MB at once, well under streamMs */
        val total = 8 * 1024 * 1024
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: $total\r\n\r\n")
            try { val chunk = ByteArray(64 * 1024) { 'b'.code.toByte() }; var left = total; while (left > 0) { val n = minOf(left, chunk.size); s.outputStream.write(chunk, 0, n); left -= n }; s.outputStream.flush() } catch (_: Exception) { return@add }
        }
        val o = relayWith(pool(rt = 600), get, Http1.Limits(streamMs = 10_000))
        assertNull(o.threw)
        val bodyStart = o.text.indexOf("\r\n\r\n")
        val got = if (bodyStart >= 0) o.bytes.size - (bodyStart + 4) else 0
        assertEquals("a fast 8 MB stream must arrive whole; got $got B in ${o.ms} ms", total, got)
    }

@Test fun aStreamedSubresourceInsideTheStreamDeadlineCompletesWhole_regression() {
        /* the same drip under the deadline: the body arrives whole; the deadline ends only true stalls */
        script.add { s, _ ->
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: application/javascript\r\nContent-Length: 10\r\n\r\n")
            try { repeat(10) { Thread.sleep(100); w(s, "a") } } catch (_: Exception) { return@add }
        }
        val o = relayWith(pool(rt = 600), get, Http1.Limits(streamMs = 5_000))
        assertNull(o.threw)
        assertEquals("aaaaaaaaaa", o.body)
        assertEquals("the default is parity with BODY_TOTAL_MS: a full page over the rewrite cap already lives with that bound", 120_000L, Http1.Limits().streamMs)
    }
}
