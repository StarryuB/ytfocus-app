package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x500.X500Name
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
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*
import kotlin.concurrent.thread

/* Browser cache against the rewrite (lane/rewrite-sw, not yet run). RED now: a document request must not carry
   If-None-Match / If-Modified-Since / If-Range upstream (a 304 would show a page cached before the filter state),
   and an injected document must not carry Cache-Control/ETag/Last-Modified/Expires that let Chrome store or
   revalidate it. Guards: subresources keep their conditionals and validators, a 304 passes through framed. */
class CacheRewriteTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val heads = CopyOnWriteArrayList<String>()
    @Volatile private var respond: () -> ByteArray = { ByteArray(0) }
    @Volatile private var running = false
    private val host = "www.youtube.com"

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=$host")
        val t = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(t), Date(t - 60000), Date(t + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, host)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        serverCtx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")); running = true
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        while (true) {
                            val h = readHead(inp) ?: break; heads += h
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(h)?.groupValues?.get(1)?.toInt() ?: 0
                            var got = 0; val b = ByteArray(len); while (got < len) { val r = inp.read(b, got, len - got); if (r < 0) break; got += r }
                            ssl.outputStream.write(respond()); ssl.outputStream.flush()
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 2000, recheckAfterMs = 1000)
    private val injector = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }
    private fun relay(req: String): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, pool(), injector) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse("relay ends", th.isAlive); assertNull(err)
        return out.toByteArray()
    }
    private fun req(line: String, vararg h: String) = line + "\r\nHost: $host\r\n" + h.joinToString("") { it + "\r\n" } + "\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)
    private fun headOf(r: ByteArray) = text(r).substringBefore("\r\n\r\n")
    private fun hdr(head: String, n: String) = head.lines().firstOrNull { it.startsWith("$n:", true) }
    private fun pageResponse(extra: List<String>, body: String): ByteArray {
        val b = body.toByteArray(Charsets.UTF_8)
        return ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\n" +
            extra.joinToString("") { it + "\r\n" } + "\r\n").toByteArray(Charsets.ISO_8859_1) + b
    }
    private val cacheable = listOf("Cache-Control: private, max-age=3600", "ETag: \"v1\"", "Last-Modified: Mon, 01 Jan 2024 00:00:00 GMT", "Expires: Tue, 01 Jan 2030 00:00:00 GMT")

    /* ---------- RED: conditionals must not reach the origin for rewritable requests ---------- */
    @Test fun documentConditionalsAreNotForwarded() {
        respond = { pageResponse(emptyList(), "<html><head></head><body>x</body></html>") }
        relay(req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document", "If-None-Match: \"v1\"", "If-Modified-Since: Mon, 01 Jan 2024 00:00:00 GMT", "If-Range: \"v1\""))
        val h = heads.last()
        assertNull(h, hdr(h, "If-None-Match")); assertNull(h, hdr(h, "If-Modified-Since")); assertNull(h, hdr(h, "If-Range"))
    }
    /* Http1 drops validators only on GET/HEAD (RFC 9110 13.1: an If-Match / If-None-Match on a POST guards a state change and goes through) */
    @Test fun youtubeiPostConditionalsGoThroughAndGetOnesAreDropped() {
        respond = { ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}").toByteArray(Charsets.ISO_8859_1) }
        relay(req("POST /youtubei/v1/browse?prettyPrint=false HTTP/1.1", "Content-Type: application/json", "Content-Length: 2", "If-None-Match: \"v1\"") + "{}")
        assertNotNull(heads.last(), hdr(heads.last(), "If-None-Match"))
        relay(req("GET /youtubei/v1/browse HTTP/1.1", "If-None-Match: \"v1\""))
        assertNull(heads.last(), hdr(heads.last(), "If-None-Match"))
    }
    @Test fun scriptConditionalsAreForwarded() {
        respond = { ("HTTP/1.1 200 OK\r\nContent-Type: text/javascript\r\nContent-Length: 3\r\n\r\nvar").toByteArray(Charsets.ISO_8859_1) }
        relay(req("GET /s/player/a.js HTTP/1.1", "Sec-Fetch-Dest: script", "If-None-Match: \"v1\""))
        assertNotNull(heads.last(), hdr(heads.last(), "If-None-Match"))
    }

    /* ---------- RED: an injected document must not be storable or revalidatable ---------- */
    private fun assertNoStore(r: ByteArray) {
        val h = headOf(r)
        assertEquals("Cache-Control: no-cache", hdr(h, "Cache-Control"))
        assertNull(h, hdr(h, "ETag")); assertNull(h, hdr(h, "Last-Modified")); assertNull(h, hdr(h, "Expires")); assertNull(h, hdr(h, "Pragma"))
    }
    @Test fun injectedDocumentViaStreamPathIsNoStore() {
        respond = { pageResponse(cacheable, "<html><head><title>t</title></head><body><p>x</p></body></html>") }
        val r = relay(req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document"))
        assertTrue(text(r).contains("<!--INJ-->")); assertNoStore(r)
    }
    @Test fun injectedDocumentViaBufferedPathIsNoStore() {
        respond = { pageResponse(cacheable, "<html><head><script>var ytInitialData = {\"a\":1};</script></head><body>x</body></html>") }
        val r = relay(req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document"))
        assertTrue(text(r).contains("<!--INJ-->")); assertNoStore(r)
    }

    /* ---------- guards: what must keep its cache behaviour ---------- */
    @Test fun unrewrittenDocumentKeepsOriginCacheHeaders() {
        /* declared windows-1252: passed through untouched, so its cache headers go along */
        val body = "<html><head><title>café</title></head><body>x</body></html>".toByteArray(charset("windows-1252"))
        respond = { ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=windows-1252\r\nCache-Control: private, max-age=3600\r\nETag: \"v1\"\r\nContent-Length: ${body.size}\r\n\r\n").toByteArray(Charsets.ISO_8859_1) + body }
        val h = headOf(relay(req("GET /watch?v=x HTTP/1.1", "Sec-Fetch-Dest: document")))
        assertNotNull(h, hdr(h, "ETag")); assertEquals("Cache-Control: private, max-age=3600", hdr(h, "Cache-Control"))
    }
    @Test fun origin304ForADocumentPassesThroughFramed() {
        respond = { "HTTP/1.1 304 Not Modified\r\nETag: \"v1\"\r\nContent-Length: 0\r\n\r\n".toByteArray(Charsets.ISO_8859_1) }
        val r = relay(req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document"))
        val h = headOf(r)
        assertTrue(h, h.startsWith("HTTP/1.1 304")); assertNotNull(h, hdr(h, "ETag"))
        assertEquals(0, text(r).substringAfter("\r\n\r\n").length)
    }

    /* ---------- RED on 188857e: filter off (empty payload) keeps the origin cache headers ---------- */
    private val identity = HtmlProcessor { h, _, _ -> h }
    private fun relayWith(inj: HtmlProcessor, req: String): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, pool(), inj) } catch (e: Throwable) { err = e } }
        th.join(com.ytfocus.app.Slow.ms(20_000)); assertFalse("relay ends", th.isAlive); assertNull(err)
        return out.toByteArray()
    }
    private fun assertOriginCacheKept(r: ByteArray) {
        val h = headOf(r)
        assertNotNull(h, hdr(h, "ETag"))
        assertEquals("Cache-Control: private, max-age=3600", hdr(h, "Cache-Control"))
        assertNull(h, hdr(h, "Pragma"))
    }
    @Test fun filterOffStreamedDocumentKeepsCacheHeaders() {
        respond = { pageResponse(cacheable, "<html><head><title>t</title></head><body><p>x</p></body></html>") }
        assertOriginCacheKept(relayWith(identity, req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document")))
    }
    @Test fun filterOffBufferedDocumentKeepsCacheHeaders() {
        respond = { pageResponse(cacheable, "<html><head><script>var ytInitialData = {\"a\":1};</script></head><body>x</body></html>") }
        assertOriginCacheKept(relayWith(identity, req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document")))
    }

    /* ---------- cache edges on rewritten answers (audit: no defect; guards, expected PASS) ---------- */

    /** [guard, DECISION] a FILTERED youtubei JSON keeps the origin cache headers: noStoreHeaders is documents-only
     *  (Http1.kt:1249 calls it under isHtml && !wantsJson). Safe because a POST answer is not cached by a browser,
     *  and a GET on an api path revalidates unconditionally (conditionals dropped upstream,
     *  youtubeiPostConditionalsGoThroughAndGetOnesAreDropped), so the surviving ETag can never produce a 304
     *  against a filtered body. */
    @Test fun filteredYoutubeiJsonKeepsOriginCacheHeaders() {
        com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config(keywords = listOf("spam")))
        try {
            val json = """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"spam"}]}}},{"videoRenderer":{"videoId":"w","title":{"runs":[{"text":"keep me"}]}}}]}"""
            val b = json.toByteArray(Charsets.UTF_8)
            respond = { ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nCache-Control: private, max-age=60\r\nETag: \"j1\"\r\nContent-Length: ${b.size}\r\n\r\n").toByteArray(Charsets.ISO_8859_1) + b }
            val r = relay(req("POST /youtubei/v1/browse?prettyPrint=false HTTP/1.1", "Content-Type: application/json", "Content-Length: 2") + "{}")
            val h = headOf(r)
            assertTrue("the renderer was filtered: " + text(r).take(300), !text(r).contains("spam"))
            assertTrue("the other renderer survives", text(r).contains("keep me"))
            assertEquals("ETag: \"j1\"", hdr(h, "ETag"))
            assertEquals("Cache-Control: private, max-age=60", hdr(h, "Cache-Control"))
        } finally { com.ytfocus.app.inject.FilterConfig.update(com.ytfocus.app.inject.Config()) }
    }

    /** [guard, DECISION] Age is not a cache-ownership header: it survives even on an injected document. Harmless:
     *  the same answer carries no-cache, so every reuse revalidates unconditionally and Age changes nothing. */
    @Test fun anInjectedDocumentKeepsTheOriginAge() {
        respond = { pageResponse(cacheable + listOf("Age: 300"), "<html><head><title>t</title></head><body><p>x</p></body></html>") }
        val r = relay(req("GET /results?search_query=a HTTP/1.1", "Sec-Fetch-Dest: document"))
        assertTrue(text(r).contains("<!--INJ-->")); assertNoStore(r)
        assertEquals("Age: 300", headOf(r).let { hdr(it, "Age") })
    }
}
