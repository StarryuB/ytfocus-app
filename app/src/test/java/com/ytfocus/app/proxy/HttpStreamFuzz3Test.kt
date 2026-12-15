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
class HttpStreamFuzz3Test {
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

    // ---- http-stream-fuzz3: added tests ----
    @Test fun chunkSizeRefusesLeadingWhitespaceButKeepsSpaceBeforeTheExtension() {
        for (bad in listOf(" 5", "\t5", "  ff")) try { Http1.chunkSize(bad); fail("'$bad' must be refused") } catch (e: Http1.BadRequest) { }
        assertEquals(5L, Http1.chunkSize("5 ;ext=1"))
        assertEquals(255L, Http1.chunkSize("ff"))
        assertEquals(255L, Http1.chunkSize("FF;x"))
    }

    @Test fun readChunkedWithAHugeChunkSizeIsBodyTooLargeNotAPlainIOException() {
        for (sz in listOf("7fffffffffffff", "fffffffffffffff", "4000001", "2000000")) {
            try { Http1.readChunked(BufferedInputStream("$sz\r\nabc".toByteArray().inputStream())); fail("$sz must be refused") }
            catch (e: Http1.BodyTooLarge) { }
        }
    }

    @Test fun requestWithAHugeChunkSizeIsNotRefusedForItsSizeAlone() {
        /* no 413 for a size, however big: the body streams on like a big Content-Length. This client vanishes after 3 bytes of a 2^51 chunk, so its flow ends quietly and the origin only saw the streamed start. */
        val o = relay(pool(), "POST /x HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n7fffffffffffff\r\nabc")
        assertFalse("size alone is never a 413, got '${o.status.take(60)}'", o.status.startsWith("HTTP/1.1 413"))
        /* the origin counts the hit on its own thread, so wait for it instead of reading the counter the instant the client flow ends: under load the increment lands a few milliseconds later, and a fixed sleep would be the same race with a bigger number */
        val deadline = System.currentTimeMillis() + 2_000
        while (hits.get() < 1 && System.currentTimeMillis() < deadline) Thread.sleep(5)
        assertEquals("the origin saw the request start to stream", 1, hits.get())
    }

    private fun chunkedBytes(b: ByteArray) = "${b.size.toString(16)}\r\n".toByteArray() + b + "\r\n0\r\n\r\n".toByteArray()
    private fun teOrigin(te: String, body: ByteArray) = { s: SSLSocket, _: Req ->
        val o = s.outputStream
        o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: $te\r\n\r\n".toByteArray()); o.write(body); o.flush()
    }

    @Test fun responseTransferEncodingGzipChunkedIsA502() {
        repeat(2) { script.add(teOrigin("gzip, chunked", chunkedBytes(gz(PAGE.toByteArray())))) }
        val o = relay(pool(), get)
        assertTrue("got '${o.status.take(60)}'", o.status.startsWith("HTTP/1.1 502"))
    }

    @Test fun responseTransferEncodingChunkedGzipIsA502() {
        repeat(2) { script.add(teOrigin("chunked, gzip", chunkedBytes(gz(PAGE.toByteArray())))) }
        val o = relay(pool(), get)
        assertTrue("got '${o.status.take(60)}'", o.status.startsWith("HTTP/1.1 502"))
    }

    @Test fun responseTransferEncodingNotEndingInChunkedWithContentLengthIsA502() {
        repeat(2) { script.add { s, _ -> w(s, htmlResp("Transfer-Encoding: gzip\r\n")) } }
        val o = relay(pool(), get)
        assertTrue("got '${o.status.take(60)}'", o.status.startsWith("HTTP/1.1 502"))
    }

    @Test fun plainChunkedStillWorks_regression() {
        script.add(teOrigin("chunked", chunkedBytes(PAGE.toByteArray())))
        val o = relay(pool(), get)
        assertWellFormed(o, "plain chunked")
        assertTrue(o.body, o.body.contains("<!--INJ--></head>"))
    }

    @Test fun headAnswerMayCarryAnyTransferEncoding_regression() {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nTransfer-Encoding: gzip, chunked\r\n\r\n") }
        val o = relay(pool(), "HEAD /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertTrue("got '${o.status.take(60)}'", o.status.startsWith("HTTP/1.1 200"))
    }

    @Test fun chunkedPageEndingAtZeroChunkThenCloseIsStillDelivered() {
        script.add { s, _ ->
            val o = s.outputStream
            val b = PAGE.toByteArray()
            o.write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nTransfer-Encoding: chunked\r\n\r\n${b.size.toString(16)}\r\n".toByteArray())
            o.write(b); o.write("\r\n0\r\n".toByteArray()); o.flush()
        }
        val o = relay(pool(), get)
        assertWellFormed(o, "zero chunk then close")
        assertTrue(o.body, o.body.contains("<!--INJ--></head>"))
    }
}
