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
 * Charset handling of the buffered HTTP/1.1 relay: a fake TLS origin misbehaves in one way per
 * connection. What the user sees must be a complete HTTP answer (the real one, or a clean 502 page)
 * within a bounded time, a non-idempotent request must never be sent twice, and the next request must work.
 */
class RelayCharsetTest {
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


    private fun rawBody(o: Out): ByteArray { val i = o.bytes.indices.firstOrNull { it + 3 < o.bytes.size && o.bytes[it] == 13.toByte() && o.bytes[it + 1] == 10.toByte() && o.bytes[it + 2] == 13.toByte() && o.bytes[it + 3] == 10.toByte() } ?: return ByteArray(0); return clientBody(o.bytes) }
    private fun serve(ctype: String, body: ByteArray, path: String = "/feed") {
        script.add { s, _ -> s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray() + body); s.outputStream.flush() }
    }
    private val page = "<!doctype html><html><head><title>t \u00e9\u1ec7 \u00fc</title></head><body>caf\u00e9 hello</body></html>"
    private fun untouched(ctype: String, body: ByteArray, what: String) {
        serve(ctype, body)
        val o = relay(pool(), get)
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertArrayEquals("$what: body must reach the client byte for byte", body, rawBody(o))
        assertEquals("$what: not injected", 0, injected.get())
    }
    private fun rewritten(ctype: String, body: ByteArray, what: String) {
        serve(ctype, body)
        val o = relay(pool(), get)
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertTrue("$what: processor called for head and tail only", injected.get() in 1..2)
        assertEquals("$what: marker once", 1, count(String(rawBody(o), Charsets.UTF_8), "<!--INJ-->"))
        assertEquals("$what: rest intact", String(body, Charsets.UTF_8).replace("</head>", "<!--INJ--></head>"), String(rawBody(o), Charsets.UTF_8))
    }

    @Test fun latin1HtmlIsRelayedByteForByte() = untouched("text/html; charset=iso-8859-1", page.toByteArray(Charsets.ISO_8859_1).let { b -> b.map { if (it.toInt() == 63) 0x41.toByte() else it }.toByteArray() }, "iso-8859-1")
    @Test fun windows1252HtmlIsRelayedByteForByte() = untouched("text/html; charset=windows-1252", "<html><head></head><body>\u201cquoted\u201d \u20ac</body></html>".toByteArray(charset("windows-1252")), "windows-1252")
    @Test fun utf16HtmlIsRelayedByteForByte() = untouched("text/html; charset=utf-16", page.toByteArray(Charsets.UTF_16), "utf-16 with BOM")
    @Test fun utf16LeWithoutDeclaredCharsetIsRelayedByteForByte() = untouched("text/html", byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + page.toByteArray(Charsets.UTF_16LE), "utf-16le BOM, no charset")
    /** The page is answered head-first, so the injection (valid UTF-8 head) happens; the invalid bytes after the head must still arrive byte for byte. */
    @Test fun invalidUtf8WithoutCharsetKeepsItsBytesIntact() {
        val tailBytes = "<body>".toByteArray() + byteArrayOf(0xE9.toByte(), 0xFF.toByte(), 0xC3.toByte()) + "</body></html>".toByteArray()
        val bodyAll = "<html><head></head>".toByteArray() + tailBytes
        serve("text/html", bodyAll)
        val o = relay(pool(), get)
        val got = rawBody(o)
        val marker = "<!--INJ-->".toByteArray()
        assertTrue("tail bytes arrive byte for byte", String(got, Charsets.ISO_8859_1).endsWith(String(tailBytes, Charsets.ISO_8859_1)))
        assertTrue("head is injected once or the page is untouched", got.size == bodyAll.size || got.size == bodyAll.size + marker.size)
    }
    @Test fun utf8VariantsAreStillRewritten() {
        rewritten("text/html; charset=utf-8", page.toByteArray(), "utf-8")
        injected.set(0); rewritten("text/html; charset=\"UTF-8\"", page.toByteArray(), "quoted upper UTF-8")
        injected.set(0); rewritten("text/html;charset=UTF8", page.toByteArray(), "UTF8")
        injected.set(0); rewritten("text/html", page.toByteArray(), "no charset")
        injected.set(0); rewritten("text/html; charset=us-ascii", "<html><head></head><body>plain</body></html>".toByteArray(), "us-ascii")
    }
    @Test fun charsetDecisionUnit() {
        fun ok(ct: String, b: ByteArray = "x".toByteArray()) = Http1.utf8Rewritable(ct, b)
        assertTrue(ok("text/html")); assertTrue(ok("text/html; charset=utf-8")); assertTrue(ok("text/html; Charset=\"UTF-8\"; x=y"))
        assertFalse(ok("text/html; charset=iso-8859-1")); assertFalse(ok("text/html; charset=utf-16")); assertFalse(ok("text/html; charset=shift_jis"))
        assertFalse(ok("text/html", byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0, 60))); assertFalse(ok("text/html", byteArrayOf(0xC3.toByte())))
        assertTrue(ok("text/html", "t\u1ec7".toByteArray())); assertTrue(ok("text/html", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 60)))
    }
}
