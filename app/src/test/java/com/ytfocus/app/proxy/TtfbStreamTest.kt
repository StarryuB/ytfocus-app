package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import com.ytfocus.app.inject.PageInjector
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Time to first byte: an HTML answer must start reaching the browser as soon as the page head is through,
 * not after the whole body was read. The origin here sends the head, then WAITS until the client has been written to
 * (or 4 s), then sends the rest. The injected bytes must stay identical to the old fully buffered result.
 */
class TtfbStreamTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    @Volatile private var running = true
    @Volatile private var part1 = ""
    @Volatile private var part2 = ""
    @Volatile private var gzip = false
    @Volatile private var chunkedOrigin = true
    @Volatile private var gate = CountDownLatch(1)
    @Volatile private var releasedByClient = false

    private val payload = "<style id=\"ytf-css\">.x{display:none}</style><script id=\"ytf-js\">var q=1;</script>"
    @Volatile private var injector = HtmlProcessor { h, _, _ -> PageInjector.splice(h, payload) }
    @Volatile private var gateOn = ""
    @Volatile private var ctypeOrigin = "text/html; charset=utf-8"
    @Volatile private var reqPath = "/results?search_query=a"

    private fun ctxFor(san: String): Pair<SSLContext, SSLContext> {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san"); val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val srv = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        return srv to SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
    }
    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun chunk(o: OutputStream, d: ByteArray) { o.write((Integer.toHexString(d.size) + "\r\n").toByteArray()); o.write(d); o.write("\r\n".toByteArray()); o.flush() }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        raw.soTimeout = 20_000
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream); val o = ssl.outputStream
                        while (true) {
                            readHead(inp) ?: break
                            val p1: ByteArray; val p2: ByteArray
                            if (gzip) {
                                val bo = ByteArrayOutputStream(); val gz = GZIPOutputStream(bo, true)
                                gz.write(part1.toByteArray()); gz.flush(); p1 = bo.toByteArray(); bo.reset()
                                gz.write(part2.toByteArray()); gz.finish(); p2 = bo.toByteArray()
                            } else { p1 = part1.toByteArray(); p2 = part2.toByteArray() }
                            val enc = if (gzip) "Content-Encoding: gzip\r\n" else ""
                            if (chunkedOrigin) {
                                o.write(("HTTP/1.1 200 OK\r\nContent-Type: ${ctypeOrigin}\r\n${enc}Transfer-Encoding: chunked\r\n\r\n").toByteArray()); o.flush()
                                chunk(o, p1)
                                releasedByClient = gate.await(4, TimeUnit.SECONDS)
                                chunk(o, p2)
                                o.write("0\r\n\r\n".toByteArray()); o.flush()
                            } else {
                                o.write(("HTTP/1.1 200 OK\r\nContent-Type: ${ctypeOrigin}\r\n${enc}Content-Length: ${p1.size + p2.size}\r\n\r\n").toByteArray()); o.write(p1); o.flush()
                                releasedByClient = gate.await(4, TimeUnit.SECONDS)
                                o.write(p2); o.flush()
                            }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> java.net.InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 8000)

    /** Collects what the relay writes; the first write opens the gate the origin is waiting on. */
    private inner class Sink : OutputStream() {
        val all = ByteArrayOutputStream(); @Volatile var firstAtMs = -1L; val t0 = System.nanoTime()
        override fun write(b: Int) { write(byteArrayOf(b.toByte()), 0, 1) }
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len > 0 && firstAtMs < 0) { firstAtMs = (System.nanoTime() - t0) / 1_000_000; if (gateOn.isEmpty()) gate.countDown() }
            all.write(b, off, len)
            if (gateOn.isNotEmpty() && String(all.toByteArray(), Charsets.ISO_8859_1).contains(gateOn)) gate.countDown()
        }
    }

    private fun decodeBody(resp: ByteArray): Pair<String, ByteArray> {
        val s = String(resp, Charsets.ISO_8859_1); val i = s.indexOf("\r\n\r\n"); val hd = s.substring(0, i); var p = i + 4
        if (hd.contains("Transfer-Encoding: chunked", true)) {
            val out = ByteArrayOutputStream()
            while (true) {
                val e = s.indexOf("\r\n", p); val n = s.substring(p, e).trim().toInt(16); p = e + 2
                if (n == 0) break
                out.write(resp, p, n); p += n + 2
            }
            return hd to out.toByteArray()
        }
        return hd to resp.copyOfRange(p, resp.size)
    }

    private fun run(): Pair<Sink, String> {
        gate = CountDownLatch(1); releasedByClient = false
        val sink = Sink()
        val p = pool()
        val keep = Http1.relay(BufferedInputStream(ByteArrayInputStream("GET $reqPath HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n".toByteArray())), sink, "www.youtube.com", p, injector)
        p.clear()
        assertTrue("keep-alive must survive", keep)
        val (hd, body) = decodeBody(sink.all.toByteArray())
        assertTrue(hd, hd.startsWith("HTTP/1.1 200"))
        return sink to String(body, Charsets.UTF_8)
    }

    private val head = "<!doctype html><html><head><title>t \u00fc</title><script>var s=\"</head>\";</script></head><body>"
    private val rest = "<p>rest \u00fc\u00ef \u4e2d</p><script>var ytX=1;</script></body></html>"
    private fun expected(full: String) = PageInjector.splice(full, payload)

    @Test fun firstByteBeforeBodyDone_identity() {
        part1 = head; part2 = rest; gzip = false; chunkedOrigin = true
        val (sink, body) = run()
        assertTrue("first client byte must come before the origin sends the rest of the body (origin saw the client written to: $releasedByClient)", releasedByClient)
        assertEquals(expected(head + rest), body)
        assertTrue(sink.firstAtMs >= 0)
    }
    @Test fun firstByteBeforeBodyDone_gzip() {
        part1 = head; part2 = rest; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertTrue("gzip: first client byte must come before the rest of the body", releasedByClient)
        assertEquals(expected(head + rest), body)
    }
    @Test fun firstByteBeforeBodyDone_contentLength() {
        part1 = head; part2 = rest; gzip = false; chunkedOrigin = false
        val (_, body) = run()
        assertTrue("content-length origin: first client byte must come before the rest of the body", releasedByClient)
        assertEquals(expected(head + rest), body)
    }
    @Test fun outputIdenticalWhenNoHeadClose() {
        part1 = "<html><body>no head here"; part2 = "<p>x</p></html>"; gzip = false; chunkedOrigin = true
        gate.countDown()
        val (_, body) = run()
        assertEquals(expected(part1 + part2), body)
    }
    @Test fun outputIdenticalWhenEmbeddedJsonInHead() {
        part1 = "<html><head><script>var ytInitialData = {\"a\":1};</script></head><body>"; part2 = "<p>y</p></body></html>"; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertEquals(expected(part1 + part2), body)
    }
    @Test fun outputIdenticalWhenHeadCloseSplitAcrossChunks() {
        part1 = "<html><head><title>t</title></he"; part2 = "ad><body>z</body></html>"; gzip = false; chunkedOrigin = true
        val (_, body) = run()
        assertEquals(expected(part1 + part2), body)
    }

    /* the rest of the page must not wait for the whole body: pieces before the embedded-JSON script go out as they arrive */
    @Test fun bodyScriptsStreamBeforeBodyDone() {
        part1 = head + "<p>m</p><script src=\"/a.js\"></script>"; part2 = rest; gzip = true; chunkedOrigin = true
        gateOn = "src=\"/a.js\"></script>"
        val (_, body) = run()
        assertTrue("body markup/scripts before the end of the page must reach the client before the origin sends the rest", releasedByClient)
        assertEquals(expected(part1 + part2), body)
    }
    @Test fun bodyScriptsStreamBeforeBodyDone_identityContentLength() {
        part1 = head + "<p>m</p><script src=\"/a.js\"></script>"; part2 = rest; gzip = false; chunkedOrigin = false
        gateOn = "src=\"/a.js\"></script>"
        val (_, body) = run()
        assertTrue(releasedByClient)
        assertEquals(expected(part1 + part2), body)
    }
    private val jsonRewriter = HtmlProcessor { h, _, _ -> PageInjector.splice(h.replace("ytInitialData = {\"v\":1}", "ytInitialData = {\"v\":2}"), payload) }
    @Test fun embeddedJsonStillRewrittenWhenStreamed() {
        injector = jsonRewriter
        part1 = head + "<p>m</p><script src=\"/a.js\"></script><script>var ytInitialData = {\"v\":"
        part2 = "1};</script><p>z</p><script src=\"/b.js\"></script></body></html>"
        gateOn = "src=\"/a.js\"></script>"; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertTrue(releasedByClient)
        assertTrue(body, body.contains("ytInitialData = {\"v\":2}"))
        assertFalse(body, body.contains("{\"v\":1}"))
        assertEquals(jsonRewriter.process(part1 + part2, "www.youtube.com", false), body)
    }
    @Test fun embeddedJsonMarkerSplitAcrossChunks() {
        injector = jsonRewriter
        part1 = head + "<script src=\"/a.js\"></script><script>var ytInitialDa"
        part2 = "ta = {\"v\":1};</script></body></html>"
        gateOn = "src=\"/a.js\"></script>"; gzip = false; chunkedOrigin = true
        val (_, body) = run()
        assertTrue(releasedByClient)
        assertEquals(jsonRewriter.process(part1 + part2, "www.youtube.com", false), body)
        assertTrue(body, body.contains("{\"v\":2}"))
    }
    @Test fun streamedPiecesIdenticalForManyScripts() {
        part1 = head + (1..40).joinToString("") { "<script src=\"/s$it.js\"></script><div>$it \u00fc</div>" }
        part2 = (41..80).joinToString("") { "<script>var a$it=1;</script>" } + "</body></html>"
        gateOn = "src=\"/s40.js\"></script>"; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertTrue(releasedByClient)
        assertEquals(expected(part1 + part2), body)
    }

    /* subresources (scripts, css, images) are not rewritten: they must stream, not wait for the whole body */
    @Test fun scriptStreamsBeforeBodyDone_chunked() {
        ctypeOrigin = "application/javascript"; reqPath = "/s/player/x/base.js"
        part1 = "A".repeat(2000); part2 = "B".repeat(500); gzip = false; chunkedOrigin = true
        gateOn = "AAAA"
        val (_, body) = run()
        assertTrue("a non-HTML response must reach the client before the origin has sent its whole body", releasedByClient)
        assertEquals(part1 + part2, body)
    }
    @Test fun scriptStreamsBeforeBodyDone_contentLength() {
        ctypeOrigin = "text/css"; reqPath = "/s/x.css"
        part1 = "A".repeat(2000); part2 = "B".repeat(500); gzip = false; chunkedOrigin = false
        gateOn = "AAAA"
        val (hd, body) = run()
        assertTrue(releasedByClient)
        assertEquals(part1 + part2, body)
    }
    /* "var ytInitialPlayerResponse = null;" is not embedded JSON: it must not hold the page back (on the search page it sat in front of the base.js script tag) */
    @Test fun nullPlayerResponseDoesNotHoldLaterScripts() {
        val rw = HtmlProcessor { h, _, _ -> PageInjector.splice(com.ytfocus.app.inject.EmbeddedJson.rewriteVar(h, "ytInitialData") { it.replace("\"v\":1", "\"v\":2") }, payload) }
        injector = rw
        part1 = head + "<script>var ytInitialPlayerResponse = null;</script><script id=\"base-js\" src=\"/base.js\"></script><script>var ytInitialData = '\\x7b\\x22v\\x22:"
        part2 = "1\\x7d';</script><p>z</p></body></html>"
        gateOn = "src=\"/base.js\"></script>"; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertTrue("the base.js tag must reach the client before the origin sends the rest of the page", releasedByClient)
        assertEquals(rw.process(part1 + part2, "www.youtube.com", false), body)
        assertTrue(body, body.contains("v\\x22\\x3a2"))
    }

    /* the real search document: everything up to and including the base.js tag is sent before the 230 KB data tail is read */
    @Test fun realSearchDocBaseJsStreamsBeforeDataTail() {
        com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("freecodecamp")))
        val doc = java.util.zip.GZIPInputStream(javaClass.getResourceAsStream("/real-search-m.html.gz")!!).readBytes().toString(Charsets.UTF_8)
        val b = doc.indexOf("id=\"base-js\""); val cut = doc.indexOf("</script>", b) + 9
        val rw = HtmlProcessor { h, _, _ -> PageInjector.splice(com.ytfocus.app.inject.EmbeddedJson.rewriteVar(h, "ytInitialData") { com.ytfocus.app.inject.JsonFilter.processInitialData(it) }, payload) }
        injector = rw
        part1 = doc.substring(0, cut); part2 = doc.substring(cut)
        gateOn = "id=\"base-js\""; gzip = true; chunkedOrigin = true
        val (_, body) = run()
        assertTrue("base.js tag must reach the client before the data tail", releasedByClient)
        assertEquals(rw.process(doc, "www.youtube.com", false), body)
        assertTrue(body.length < doc.length)
    }
    /* phase log: the streamed rewrite reports how long the held part took to process and how many bytes went in and out */
    @Test fun streamLogHasRewritePhases() {
        val lines = java.util.concurrent.CopyOnWriteArrayList<String>()
        TtfbLog.sink = { lines.add(it) }
        try {
            val rw = HtmlProcessor { h, _, _ -> PageInjector.splice(com.ytfocus.app.inject.EmbeddedJson.rewriteVar(h, "ytInitialData") { it.replace("\"v\":1", "\"v\":2") }, payload) }
            injector = rw
            part1 = head + "<script src=\"/a.js\"></script><script>var ytInitialData = {\"v\":"; part2 = "1};</script><p>z</p></body></html>"
            gateOn = "src=\"/a.js\"></script>"; gzip = true; chunkedOrigin = true
            val (_, body) = run()
            assertEquals(rw.process(part1 + part2, "www.youtube.com", false), body)
        } finally { TtfbLog.sink = null }
        val l: String? = lines.firstOrNull { it.contains("mode=stream") }
        assertNotNull("no stream TTFB line: $lines", l)
        val m = Regex(" dec=([\\d.]+) proc=([\\d.]+) inB=(\\d+) outB=(\\d+)").find(l!!)
        assertNotNull("no phase fields in: $l", m)
        assertTrue(l, m!!.groupValues[3].toInt() > 0 && m.groupValues[4].toInt() > 0)
        assertTrue(l, m.groupValues[2].toDouble() >= 0.0)
    }
}
