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
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * lane/fuzz-ytf. Origin RESPONSE parsing: chunk framing, interim answers, Content-Length next to chunked, bodiless answers,
 * raw bytes in header values, br and corrupt gzip. A fake TLS origin sends SYNTHETIC bytes. Written from reading Http1.relay, NOT yet run.
 * Tests marked (regression) are expected to pass on the current code; the others are RED by reading.
 */
class ResponseFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val head: String = "")
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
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
                        val head = readHead(inp)
                        if (head != null) {
                            val line = head.substringBefore("\r\n")
                            behavior?.invoke(ssl, Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), head))
                                ?: w(ssl, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok")
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 600)
    private val injecting = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }

    private class Out(val bytes: ByteArray, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        val head get() = text.substringBefore("\r\n\r\n")
        fun hdr(name: String) = head.split("\r\n").drop(1).firstOrNull { it.startsWith("$name:", true) }?.substringAfter(':')?.trim()
    }
    private fun relay(req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool(), injecting) } catch (e: Throwable) { err = e } }
        th.join(20_000); assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), err)
    }
    private val get = "GET /x HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun w(s: SSLSocket, text: String) = wb(s, text.toByteArray(Charsets.ISO_8859_1))
    private fun wb(s: SSLSocket, b: ByteArray) { s.outputStream.write(b); s.outputStream.flush() }
    /** a GET is retried once on a fresh connection: give both connections the same misbehaviour */
    private fun twice(f: (SSLSocket, Req) -> Unit) { script.add(f); script.add(f) }
    private val octet = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n"
    private fun complete(o: Out) = o.text.endsWith("0\r\n\r\n")

    @Test fun chunkSizeGarbageMidBodyIsNotPresentedAsComplete_regression() {
        script.add { s, _ -> w(s, octet + "Transfer-Encoding: chunked\r\n\r\n3\r\nabc\r\nzz\r\nabc\r\n0\r\n\r\n") }
        val o = relay(get); assertNull(o.threw); assertFalse("a broken stream must not end with the terminating chunk", complete(o))
    }
    @Test fun chunkNotFollowedByCrlfIsNotPresentedAsComplete() {
        script.add { s, _ -> w(s, octet + "Transfer-Encoding: chunked\r\n\r\n3\r\nabcXX\r\n0\r\n\r\n") }
        val o = relay(get); assertNull(o.threw); assertFalse("junk where the chunk's CRLF belongs", complete(o))
    }
    @Test fun plusSignInChunkSizeIsNotPresentedAsComplete() {
        script.add { s, _ -> w(s, octet + "Transfer-Encoding: chunked\r\n\r\n+3\r\nabc\r\n0\r\n\r\n") }
        val o = relay(get); assertNull(o.threw); assertFalse("'+3' is not a chunk size", complete(o))
    }
    @Test fun chunkExtensionsAndTrailersAreAccepted_regression() {
        script.add { s, _ -> w(s, octet + "Transfer-Encoding: chunked\r\n\r\n3;name=\"a;b\"\r\nabc\r\n0;last\r\nX-Trailer: 1\r\n\r\n") }
        val o = relay(get); assertTrue(complete(o)); assertTrue(String(clientBody(o.bytes), Charsets.ISO_8859_1) == "abc")
    }
    @Test fun twoHundredInterimAnswersGet502() {
        twice { s, _ -> w(s, "HTTP/1.1 103 Early Hints\r\nLink: </a>; rel=preload\r\n\r\n".repeat(200) + "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok") }
        val o = relay(get); assertTrue("an interim-answer flood is refused, got '${o.status}'", o.status.startsWith("HTTP/1.1 502"))
    }
    @Test fun fewInterimAnswersAreSkipped_regression() {
        script.add { s, _ -> w(s, "HTTP/1.1 103 Early Hints\r\nLink: </a>; rel=preload\r\n\r\nHTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok") }
        val o = relay(get); assertEquals("HTTP/1.1 200 OK", o.status)
    }
    @Test fun switchingProtocolsFromTheOriginIsNotRelayedAsAnInterimAnswer() {
        twice { s, _ -> wb(s, "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n\r\n".toByteArray() + byteArrayOf(0x81.toByte(), 5) + "hello".toByteArray()) }
        val o = relay(get); assertNull(o.threw); assertTrue("got '${o.status}'", o.status.startsWith("HTTP/1.1 502"))
    }
    @Test fun contentLengthNextToChunkedFollowsChunked() {
        script.add { s, _ -> w(s, octet + "Content-Length: 5\r\nTransfer-Encoding: chunked\r\n\r\na\r\n0123456789\r\n0\r\n\r\n") }
        val o = relay(get); assertNull(o.threw)
        val body = clientBody(o.bytes)
        val cl = o.hdr("Content-Length")?.toIntOrNull()
        if (cl != null) assertEquals("Content-Length must describe the body that follows", body.size, cl)
        assertEquals("the whole chunked body arrives", "0123456789", String(body, Charsets.ISO_8859_1))
    }
    @Test fun bodilessAnswersCarryNoInventedContentLength() {
        script.add { s, _ ->
            val i = BufferedInputStream(s.inputStream)
            w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\n\r\n")             // HEAD answer without a length
            readHead(i); w(s, "HTTP/1.1 204 No Content\r\nX-A: 1\r\n\r\n")
            readHead(i); w(s, "HTTP/1.1 304 Not Modified\r\nETag: \"a\"\r\n\r\n")
        }
        val p = pool()
        fun one(req: String): Out { val out = ByteArrayOutputStream(); Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), out, "www.youtube.com", p, injecting); return Out(out.toByteArray(), null) }
        val h = one("HEAD /x HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertNull("HEAD: no Content-Length 0 when the origin gave none (it would describe an empty page)", h.hdr("Content-Length"))
        val n = one("GET /a HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertNull("204 must not carry Content-Length (RFC 9110 8.6)", n.hdr("Content-Length"))
        val m = one("GET /b HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n")
        assertNull("304: no invented Content-Length 0", m.hdr("Content-Length"))
    }
    @Test fun rawUtf8BytesInAHeaderValueSurvive() {
        val v = "Tiếng Việt".toByteArray(Charsets.UTF_8)
        script.add { s, _ -> wb(s, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nX-Name: ".toByteArray() + v + "\r\n\r\nok".toByteArray()) }
        val o = relay(get)
        val i = o.bytes.toList().windowed(v.size).indexOfFirst { it == v.toList() }
        assertTrue("the header bytes reach the client unchanged, not as '?'", i >= 0)
    }
    @Test fun corruptGzipHtmlPassesThroughUntouched() {
        val page = "<!doctype html><html><head><title>t</title></head><body>" + "hello ".repeat(500) + "</body></html>"
        val full = ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(page.toByteArray()) } }.toByteArray()
        val cut = full.copyOf(full.size / 2)
        script.add { s, _ -> wb(s, ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${cut.size}\r\n\r\n").toByteArray() + cut) }
        val o = relay(get); assertNull(o.threw)
        assertEquals("gzip", o.hdr("Content-Encoding")); assertArrayEquals(cut, clientBody(o.bytes))
    }
    @Test fun brotliHtmlPassesThroughUntouchedWithItsEncodingHeader() {
        val junk = ByteArray(300) { (it * 7).toByte() }
        script.add { s, _ -> wb(s, ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: br\r\nContent-Length: ${junk.size}\r\n\r\n").toByteArray() + junk) }
        val o = relay(get); assertNull(o.threw)
        assertEquals("br", o.hdr("Content-Encoding")); assertArrayEquals(junk, clientBody(o.bytes))
    }

    // ---- regression for the other users of the changed code (streamHtml writer, request writer, 304, CL+chunked HTML) ----
    private val utf8 = "Tiếng Việt".toByteArray(Charsets.UTF_8)
    private fun has(b: ByteArray, v: ByteArray) = b.toList().windowed(v.size).any { it == v.toList() }
    private val PAGE = "<!doctype html><html><head><title>t</title></head><body>hello</body></html>"

    @Test fun requestHeaderBytesReachTheOriginUnchanged() {
        var seen = ""
        script.add { s, r -> seen = r.head; w(s, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok") }
        relay("GET /x HTTP/1.1\r\nHost: www.youtube.com\r\nX-Name: " + String(utf8, Charsets.ISO_8859_1) + "\r\n\r\n")
        assertTrue("origin saw the bytes as sent", has(seen.toByteArray(Charsets.ISO_8859_1), utf8))
    }
    @Test fun htmlAnswerHeaderBytesSurviveTheStreamedHeadWriter() {
        script.add { s, _ -> wb(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nX-Name: ".toByteArray() + utf8 + "\r\nContent-Length: ${PAGE.length}\r\n\r\n$PAGE".toByteArray()) }
        val o = relay(get); assertNull(o.threw)
        assertTrue("header bytes reach the client unchanged on the HTML path", has(o.bytes, utf8))
        assertTrue("the page is still injected", String(clientBody(o.bytes), Charsets.UTF_8).contains("<!--INJ-->"))
    }
    @Test fun htmlWithContentLengthAndChunkedIsInjectedOnceAndComplete() {
        val chunked = Integer.toHexString(PAGE.length) + "\r\n" + PAGE + "\r\n0\r\n\r\n"
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 7\r\nTransfer-Encoding: chunked\r\n\r\n$chunked") }
        val o = relay(get); assertNull(o.threw)
        val b = String(clientBody(o.bytes), Charsets.UTF_8)
        assertEquals(1, Regex("<!--INJ-->").findAll(b).count())
        assertTrue(b.contains("<!--INJ--></head>")); assertTrue("complete page", b.endsWith("</html>"))
        val cl = o.hdr("Content-Length")?.toIntOrNull(); if (cl != null) assertEquals(clientBody(o.bytes).size, cl)
    }
    @Test fun notModifiedWithTheOriginsOwnZeroLengthKeepsItAndTheConnectionStaysUsable() {
        script.add { s, _ ->
            val i = BufferedInputStream(s.inputStream)
            w(s, "HTTP/1.1 304 Not Modified\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: 0\r\n\r\n")
            readHead(i); w(s, "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nok")
        }
        val p = pool()
        fun one(req: String): Out { val out = ByteArrayOutputStream(); Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), out, "www.youtube.com", p, injecting); return Out(out.toByteArray(), null) }
        val a = one("GET /a HTTP/1.1\r\nHost: www.youtube.com\r\nIf-None-Match: \"x\"\r\n\r\n")
        assertEquals("HTTP/1.1 304 Not Modified", a.status); assertEquals("0", a.hdr("Content-Length"))
        val b = one(get); assertEquals("HTTP/1.1 200 OK", b.status); assertEquals("ok", String(clientBody(b.bytes)))
    }
    @Test fun interimAnswerBeforeAnHtmlPageStillGivesAnInjectedPage() {
        script.add { s, _ -> w(s, "HTTP/1.1 103 Early Hints\r\nLink: </a>; rel=preload\r\n\r\nHTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${PAGE.length}\r\n\r\n$PAGE") }
        val o = relay(get); assertEquals("HTTP/1.1 200 OK", o.status); assertTrue(String(clientBody(o.bytes)).contains("<!--INJ-->"))
    }
}
