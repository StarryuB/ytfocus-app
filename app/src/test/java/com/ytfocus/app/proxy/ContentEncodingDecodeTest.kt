package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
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
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import javax.net.ssl.*

/**
 * Content-Encoding on the HTML path beyond gzip: a deflate body, and a body that carries the gzip label but was never
 * compressed. Both used to reach the browser unrewritten, which means unfiltered for deflate and a decode error (blank
 * page) for the mislabelled one. The bytes are now decoded when they really are that encoding, and a body that is not
 * gzip at all is treated as identity; anything genuinely undecodable (br, zstd, a corrupt or cut stream) still passes
 * through untouched, byte for byte.
 */
class ContentEncodingDecodeTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()

    private class Req(val method: String, val path: String)
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val hits = AtomicInteger()
    private val script = ConcurrentLinkedQueue<(SSLSocket, Req) -> Unit>()
    @Volatile private var running = true

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=$san")
        val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, CharArray(0), arrayOf(cert)) }
        val s = SSLContext.getInstance("TLS").apply { init(javax.net.ssl.KeyManagerFactory.getInstance(javax.net.ssl.KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, CharArray(0)) }.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val c = SSLContext.getInstance("TLS").apply { init(null, javax.net.ssl.TrustManagerFactory.getInstance(javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm()).apply { init(ts) }.trustManagers, null) }
        return s to c
    }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                kotlin.concurrent.thread(isDaemon = true) {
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
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '))
                            if (behavior == null) { ssl.outputStream.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok".toByteArray()); ssl.outputStream.flush() }
                            else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }

    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory as SSLSocketFactory },
        readTimeoutMs = 2000
    )

    private val injecting = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }

    private class Out(val bytes: ByteArray, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        fun hdr(name: String): String? = text.substringBefore("\r\n\r\n").split("\r\n").drop(1).firstOrNull { it.startsWith("$name:", true) }?.substringAfter(':')?.trim()
    }

    private fun relay(pool: OriginPool, req: String = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = kotlin.concurrent.thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), err)
    }

    private fun count(s: String, n: String) = s.windowed(n.length).count { it == n }
    private fun w(s: SSLSocket, text: String) { s.outputStream.write(text.toByteArray(Charsets.ISO_8859_1)); s.outputStream.flush() }
    private val PAGE = "<!doctype html><html><head><title>t</title></head><body>hello</body></html>"
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> java.util.zip.GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun deflate(b: ByteArray) = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun rawDeflate(b: ByteArray): ByteArray {
        val d = Deflater(Deflater.DEFAULT_COMPRESSION, true); d.setInput(b); d.finish()
        val buf = ByteArray(b.size + 64); val n = d.deflate(buf); d.end()
        return buf.copyOf(n)
    }

    /* ---------------- decodeForRewrite ---------------- */

    @Test fun zlibDeflateIsDecoded() {
        assertArrayEquals(PAGE.toByteArray(), Http1.decodeForRewrite("deflate", deflate(PAGE.toByteArray())))
        assertArrayEquals(PAGE.toByteArray(), Http1.decodeForRewrite(" Deflate ", deflate(PAGE.toByteArray())))
    }

    @Test fun rawDeflateIsDecodedToo() {
        assertArrayEquals(PAGE.toByteArray(), Http1.decodeForRewrite("deflate", rawDeflate(PAGE.toByteArray())))
    }

    @Test fun cutOrCorruptDeflateIsNotDecoded() {
        val z = deflate(PAGE.toByteArray())
        assertNull("cut short", Http1.decodeForRewrite("deflate", z.copyOf(z.size / 2)))
        val bad = z.copyOf(); bad[bad.size - 1] = (bad[bad.size - 1] + 1).toByte()
        assertNull("bad checksum", Http1.decodeForRewrite("deflate", bad))
        assertArrayEquals("plain text labelled deflate is identity, not an error page", PAGE.toByteArray(), Http1.decodeForRewrite("deflate", PAGE.toByteArray()))
        assertNull("binary junk labelled deflate is still passed through untouched", Http1.decodeForRewrite("deflate", byteArrayOf(0xff.toByte(), 0x00, 0xfe.toByte(), 0x80.toByte(), 0x01)))
    }

    @Test fun aPlainBodyLabelledGzipIsTreatedAsIdentity() {
        assertArrayEquals(PAGE.toByteArray(), Http1.decodeForRewrite("gzip", PAGE.toByteArray()))
        assertArrayEquals(PAGE.toByteArray(), Http1.decodeForRewrite(" GZip ", PAGE.toByteArray()))
    }

    @Test fun aRealGzipThatIsCorruptIsStillNotDecoded() {
        val g = gz(PAGE.toByteArray())
        assertNull("bad CRC", Http1.decodeForRewrite("gzip", g.copyOf(g.size - 3).also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }))
        assertNull("cut in the middle", Http1.decodeForRewrite("gzip", g.copyOf(g.size / 2)))
        assertNull("junk after the last member", Http1.decodeForRewrite("gzip", g + "junk".toByteArray()))
    }

    @Test fun brotliAndZstdAreStillNotDecoded() {
        for (e in listOf("br", "zstd", "gzip, br", "br, gzip", "compress")) assertNull(e, Http1.decodeForRewrite(e, gz(PAGE.toByteArray())))
    }

    /* ---------------- the two helpers the decode path is built from ---------------- */

    @Test fun hasGzipMagic_readsTheMemberHeaderAndNothingElse() {
        assertTrue(Http1.hasGzipMagic(gz(PAGE.toByteArray())))
        assertTrue("two bytes are enough to tell", Http1.hasGzipMagic(byteArrayOf(0x1f, 0x8b.toByte())))
        assertFalse("a plain page", Http1.hasGzipMagic(PAGE.toByteArray()))
        assertFalse("one byte is not a header", Http1.hasGzipMagic(byteArrayOf(0x1f)))
        assertFalse("empty", Http1.hasGzipMagic(ByteArray(0)))
        assertFalse("the bytes in the other order", Http1.hasGzipMagic(byteArrayOf(0x8b.toByte(), 0x1f)))
        assertFalse("a deflate body does not start like a gzip member", Http1.hasGzipMagic(deflate(PAGE.toByteArray())))
    }

    private fun callInflate(data: ByteArray, max: Long = Long.MAX_VALUE, onBytes: (Long) -> Unit = {}, nowrap: Boolean = false): ByteArray {
        val m = Http1::class.java.getDeclaredMethod("inflate", ByteArray::class.java, Long::class.javaPrimitiveType, kotlin.jvm.functions.Function1::class.java, Boolean::class.javaPrimitiveType)
        m.isAccessible = true
        try { return m.invoke(Http1, data, max, onBytes, nowrap) as ByteArray } catch (e: java.lang.reflect.InvocationTargetException) { throw e.cause ?: e }
    }

    @Test fun inflate_readsZlibAndRawAndRefusesWhatItCannotFinish() {
        val page = PAGE.toByteArray()
        assertArrayEquals("zlib", page, callInflate(deflate(page)))
        assertArrayEquals("raw", page, callInflate(rawDeflate(page), nowrap = true))
        var seen = 0L
        callInflate(deflate(page), onBytes = { seen = it })
        assertEquals("every growth step is reported, the last one is the whole body", page.size.toLong(), seen)
        val z = deflate(page)
        assertNotNull("cut short", runCatching { callInflate(z.copyOf(z.size / 2)) }.exceptionOrNull())
        assertNotNull("empty", runCatching { callInflate(ByteArray(0)) }.exceptionOrNull())
        assertNotNull("not deflate", runCatching { callInflate(page) }.exceptionOrNull())
        assertNotNull("over the cap", runCatching { callInflate(z, max = page.size - 1L) }.exceptionOrNull())
        assertNotNull("raw mode refuses a zlib body", runCatching { callInflate(z, nowrap = true) }.exceptionOrNull())
    }

    @Test fun aCorruptDeflatePageIsPassedThroughButCountedAndLogged() {
        /* the one case that can still reach the browser unfiltered: a body that claims deflate and cannot be inflated.
           It must never be silent: the page passes through byte for byte, the answer says so in the log, and the
           Home status counts it (InjectEvidence pageSkipped). */
        val full = deflate(PAGE.toByteArray())
        val z = full.copyOf(full.size / 2)
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: deflate\r\nContent-Length: ${z.size}\r\n\r\n"); s.outputStream.write(z); s.outputStream.flush() }
        val logged = java.util.Collections.synchronizedList(ArrayList<String>())
        ProxyLog.sink = { m -> logged.add(m) }
        try {
            val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
            /* a navigation, as Chrome sends it: the skipped-page count only takes requests that declare Sec-Fetch-Dest: document,
               so a subresource that cannot be decoded is not counted as a page the user saw unfiltered */
            val o = relay(pool(), "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
            assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
            assertEquals("undecodable: the label stays and the bytes are the origin's", "deflate", o.hdr("Content-Encoding"))
            assertArrayEquals("bytes untouched", z, o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            assertEquals(0, count(o.text, "<!--INJ-->"))
            assertEquals("the page is counted as unfiltered", before + 1, com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped)
            assertTrue("and the log names it: $logged", logged.any { it.startsWith("br-skip:") && it.contains("content-encoding=deflate") })
        } finally { ProxyLog.sink = null }
    }

    /* ---------------- the four deflate shapes, as named fixtures ----------------
       SYNTHETIC, built in process: no capture in this repo (or in the corpus) ever carried Content-Encoding: deflate
       (measured 2026-12-17: 0 of 16 real youtube.com responses, see results.md). They exist so that any later change to
       the decode path turns these tests red instead of quietly letting an unfiltered page through. */
    internal class DeflateFixture(val what: String, val body: ByteArray)

    private fun fixtureZlib() = DeflateFixture("synthetic: a valid zlib-wrapped deflate body", deflate(PAGE.toByteArray()))
    private fun fixtureRaw() = DeflateFixture("synthetic: a valid raw deflate body (no zlib header)", rawDeflate(PAGE.toByteArray()))
    private fun fixtureCut(): DeflateFixture {
        val z = deflate(PAGE.toByteArray())
        return DeflateFixture("synthetic: a zlib deflate body cut in the middle", z.copyOf(z.size / 2))
    }
    private fun fixtureLabelledPlain() = DeflateFixture("synthetic: an uncompressed page carrying Content-Encoding: deflate", PAGE.toByteArray())

    @Test fun theFourDeflateFixturesBehaveAsDocumented() {
        /* each row: the fixture, whether the browser must get a filtered page, or the bytes untouched + counted */
        for ((fx, mustFilter) in listOf(fixtureZlib() to true, fixtureRaw() to true, fixtureCut() to false, fixtureLabelledPlain() to true)) {
            script.clear()
            script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: deflate\r\nContent-Length: ${fx.body.size}\r\n\r\n"); s.outputStream.write(fx.body); s.outputStream.flush() }
            val logged = java.util.Collections.synchronizedList(ArrayList<String>())
            ProxyLog.sink = { m -> logged.add(m) }
            try {
                val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
                val o = relay(pool(), "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
                val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
                assertNull(fx.what, o.threw)
                assertEquals(fx.what + ": status", "HTTP/1.1 200 OK", o.status)
                if (mustFilter) {
                    assertEquals(fx.what + ": the browser gets plain bytes", "identity", o.hdr("Content-Encoding"))
                    assertEquals(fx.what + ": injected once", 1, count(o.text, "<!--INJ-->"))
                    assertTrue(fx.what + ": the page body survives", o.text.contains("hello"))
                    assertEquals(fx.what + ": Content-Length matches the body", o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1).size, o.hdr("Content-Length")!!.toInt())
                    assertEquals(fx.what + ": nothing was counted as skipped", 0, skipped)
                } else {
                    assertEquals(fx.what + ": the label and the bytes stay the origin's", "deflate", o.hdr("Content-Encoding"))
                    assertArrayEquals(fx.what + ": bytes untouched", fx.body, o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
                    assertEquals(fx.what + ": not injected", 0, count(o.text, "<!--INJ-->"))
                    assertEquals(fx.what + ": counted as a page the user saw unfiltered", 1, skipped)
                    assertTrue(fx.what + ": and logged: $logged", logged.any { it.startsWith("br-skip:") && it.contains("content-encoding=deflate") })
                }
            } finally { ProxyLog.sink = null }
        }
    }

    /* ---------------- no Content-Type at all: the browser sniffs, so the filter must too ---------------- */

    @Test fun looksLikeHtml_readsTheFirstTagOnly() {
        assertTrue(Http1.looksLikeHtml(PAGE.toByteArray()))
        assertTrue(Http1.looksLikeHtml("<!DOCTYPE html><p>x".toByteArray()))
        assertTrue(Http1.looksLikeHtml("\uFEFF  \n<html lang=en>".toByteArray()))
        assertFalse(Http1.looksLikeHtml("{\"a\":1}".toByteArray()))
        assertFalse(Http1.looksLikeHtml("hello".toByteArray()))
        assertFalse(Http1.looksLikeHtml(ByteArray(0)))
        assertFalse("xml is not html", Http1.looksLikeHtml("<?xml version=\"1.0\"?><html/>".toByteArray()))
    }

    private fun noType(body: ByteArray, path: String = "/feed"): Out {
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\n\r\n"); s.outputStream.write(body); s.outputStream.flush() }
        return relay(pool(), "GET $path HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
    }

    @Test fun anHtmlPageWithoutAContentTypeIsStillInjectedAndFiltered() {
        val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
        val o = noType(PAGE.toByteArray())
        val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("the browser sniffs HTML here, so the payload goes in", 1, count(o.text, "<!--INJ-->"))
        assertEquals("and the body is the page with the payload spliced in", PAGE.replace("</head>", "<!--INJ--></head>"), o.text.substringAfter("\r\n\r\n"))
        assertEquals("framed for the rewritten body", o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1).size, o.hdr("Content-Length")!!.toInt())
        assertEquals("a rewritten page is not counted as skipped", 0, skipped)
    }

    @Test fun aBodyWithoutAContentTypeThatIsNotHtmlIsPassedThroughButCountedAndLogged() {
        val body = "{\"contents\":\"not a page\"}".toByteArray()
        val logged = java.util.Collections.synchronizedList(ArrayList<String>())
        ProxyLog.sink = { m -> logged.add(m) }
        try {
            val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
            val o = noType(body)
            val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
            assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
            assertEquals("bytes untouched", String(body, Charsets.UTF_8), o.text.substringAfter("\r\n\r\n"))
            assertEquals("not injected", 0, count(o.text, "<!--INJ-->"))
            assertEquals("counted as a page the user may see unfiltered", 1, skipped)
            assertTrue("and logged: $logged", logged.any { it.startsWith("no-ctype-skip:") })
        } finally { ProxyLog.sink = null }
    }

    /* ---------------- Content-Type variants that still render a page ---------------- */

    @Test fun isTextishNonHtml_namesOnlyTheTypesThatRenderTextOrXml() {
        for (t in listOf("text/plain", "text/plain; charset=utf-8", "application/xhtml+xml", "application/xml", "text/xml", " TEXT/Plain ")) assertTrue(t, Http1.isTextishNonHtml(t))
        for (t in listOf("text/html", "text/html; charset=utf-8", "application/json", "application/octet-stream", "application/pdf", "image/png", "application/vnd.android.package-archive", "")) assertFalse(t, Http1.isTextishNonHtml(t))
    }

    @Test fun aTextOrXmlTypedPageThatIsReallyHtmlIsPassedThroughButCountedAndLogged() {
        for (ctype in listOf("text/plain", "application/xhtml+xml")) {
            script.clear()
            val body = PAGE.toByteArray()
            script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\nContent-Length: ${body.size}\r\n\r\n"); s.outputStream.write(body); s.outputStream.flush() }
            val logged = java.util.Collections.synchronizedList(ArrayList<String>())
            ProxyLog.sink = { m -> logged.add(m) }
            try {
                val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
                val o = relay(pool(), "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
                val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
                assertNull(ctype, o.threw); assertEquals(ctype + ": status", "HTTP/1.1 200 OK", o.status)
                assertEquals(ctype + ": bytes untouched, no payload spliced into a type we cannot rewrite", PAGE, o.text.substringAfter("\r\n\r\n"))
                assertEquals(ctype + ": counted", 1, skipped)
                assertTrue(ctype + ": logged: $logged", logged.any { it.startsWith("ctype-skip:") && it.contains(ctype) })
            } finally { ProxyLog.sink = null }
        }
    }

    @Test fun aPlainTextFileThatIsNotHtmlIsNotTouchedAndNotCounted() {
        val body = "just some notes\n".toByteArray()
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${body.size}\r\n\r\n"); s.outputStream.write(body); s.outputStream.flush() }
        val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
        val o = relay(pool(), "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
        val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("bytes untouched", "just some notes\n", o.text.substringAfter("\r\n\r\n"))
        assertEquals("a text file is not a page: not counted", 0, skipped)
    }

    @Test fun downloadsAreByteIdenticalAndNeverInjected() {
        val cases = listOf(
            "application/pdf" to ("%PDF-1.4\n".toByteArray() + ByteArray(5000) { (it % 251).toByte() }),
            "image/png" to (byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(5000) { (it * 7 % 251).toByte() }),
            "application/vnd.android.package-archive" to (byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(9000) { (it * 13 % 251).toByte() }),
            "application/octet-stream" to PAGE.toByteArray()
        )
        for ((ctype, body) in cases) {
            script.clear()
            script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\nContent-Length: ${body.size}\r\n\r\n"); s.outputStream.write(body); s.outputStream.flush() }
            val before = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped
            val o = relay(pool(), "GET /download HTTP/1.1\r\nHost: www.youtube.com\r\nSec-Fetch-Dest: document\r\n\r\n")
            val skipped = com.ytfocus.app.inject.InjectEvidence.tracker.snapshot(System.currentTimeMillis()).pageSkipped - before
            assertNull(ctype, o.threw); assertEquals(ctype + ": status", "HTTP/1.1 200 OK", o.status)
            assertArrayEquals(ctype + ": bytes identical", body, o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
            assertEquals(ctype + ": Content-Length is the origin's", body.size.toString(), o.hdr("Content-Length"))
            assertEquals(ctype + ": never injected", 0, count(o.text, "<!--INJ-->"))
            assertEquals(ctype + ": a download is not a page", 0, skipped)
        }
    }

    /* ---------------- the relay, end to end ---------------- */

    @Test fun aDeflatePageReachesTheBrowserDecodedAndInjected() {
        val z = deflate(PAGE.toByteArray())
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: deflate\r\nContent-Length: ${z.size}\r\n\r\n"); s.outputStream.write(z); s.outputStream.flush() }
        val o = relay(pool())
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("the browser gets plain bytes", "identity", o.hdr("Content-Encoding"))
        assertEquals("the payload is spliced in", 1, count(o.text, "<!--INJ-->"))
        assertTrue("and the page body is the decoded one", o.text.contains("hello"))
        assertEquals("the answer is framed for the rewritten body", o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1).size, o.hdr("Content-Length")!!.toInt())
    }

    @Test fun aPageLabelledGzipThatIsNotCompressedReachesTheBrowserIntact() {
        val raw = PAGE.toByteArray()
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: gzip\r\nContent-Length: ${raw.size}\r\n\r\n"); s.outputStream.write(raw); s.outputStream.flush() }
        val o = relay(pool())
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("the gzip label would make the browser fail to decode it: it must not survive", "identity", o.hdr("Content-Encoding"))
        assertEquals(1, count(o.text, "<!--INJ-->"))
        assertTrue(o.text.contains("hello"))
    }

    @Test fun aBrotliPageStillGoesThroughUntouched() {
        val z = gz(PAGE.toByteArray())
        script.add { s, _ -> w(s, "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Encoding: br\r\nContent-Length: ${z.size}\r\n\r\n"); s.outputStream.write(z); s.outputStream.flush() }
        val o = relay(pool())
        assertNull(o.threw); assertEquals("HTTP/1.1 200 OK", o.status)
        assertEquals("br", o.hdr("Content-Encoding"))
        assertEquals(0, count(o.text, "<!--INJ-->"))
        assertArrayEquals("bytes untouched", z, o.text.substringAfter("\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
    }

    /* A body with no Content-Type is sniffed, so the sniffer is the one place a download could be mistaken for a page and
       held for rewriting. None of these four is a document: a PDF, a PNG, an APK (a zip) and an octet-stream payload. */
    @Test fun nonDocumentBodiesAreNeverSniffedAsHtml() {
        val pdf = "%PDF-1.7\n%\u00e2\u00e3\u00cf\u00d3\n1 0 obj".toByteArray(Charsets.ISO_8859_1)
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a) + ByteArray(64)
        val apk = byteArrayOf(0x50, 0x4b, 0x03, 0x04) + ByteArray(64)
        val octet = ByteArray(64).also { for (i in it.indices) it[i] = (i * 37 % 251).toByte() }
        for ((name, b) in listOf("pdf" to pdf, "png" to png, "apk" to apk, "octet-stream" to octet)) {
            assertFalse("$name is not a page", Http1.looksLikeHtml(b))
        }
        for (t in listOf("application/pdf", "image/png", "application/vnd.android.package-archive", "application/octet-stream")) {
            assertFalse("$t is not injectable", Http1.isInjectableType(t))
            assertFalse("$t is not a textish page", Http1.isTextishNonHtml(t))
        }
    }
}
