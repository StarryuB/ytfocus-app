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
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.zip.GZIPOutputStream
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * The response headers a real m.youtube.com document carries (measured with curl on the rig, 2026-12-06:
 * three Content-Security-Policy headers incl. nonce + strict-dynamic and require-trusted-types-for,
 * a report-only CSP, gzip, alt-svc h3) go through the real relay and the real splice rule.
 */
class ProxyCspInjectionTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    @Volatile private var running = true
    @Volatile private var respond: (ByteArray) -> ByteArray = { ByteArray(0) }

    private val PAYLOAD = "<style id=\"ytf-css\">x</style>\n<script id=\"ytf-js\">y</script>\n"
    private val inject = HtmlProcessor { h, _, _ -> PageInjector.splice(h, PAYLOAD) }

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
    private fun readHead(i: InputStream): Boolean {
        var t = 0; var n = 0
        while (n < 70000) { val c = i.read(); if (c < 0) return false; n++; t = (t shl 8) or c; if (t == 0x0D0A0D0A) return true }
        return false
    }

    @Before fun up() {
        val (s, c) = ctxFor("m.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        if (readHead(inp)) { ssl.outputStream.write(respond(ByteArray(0))); ssl.outputStream.flush() }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool() = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 5000)

    private class Out(val bytes: ByteArray) {
        val head: String get() = String(bytes, Charsets.ISO_8859_1).substringBefore("\r\n\r\n")
        val bodyBytes: ByteArray get() = clientBody(bytes)
        val body: String get() = String(bodyBytes, Charsets.UTF_8)
        fun headers(name: String) = head.split("\r\n").drop(1).filter { it.substringBefore(':').equals(name, true) }.map { it.substringAfter(':').trim() }
    }
    private fun fetch(): Out {
        val out = ByteArrayOutputStream()
        val req = "GET /results?search_query=nba HTTP/1.1\r\nHost: m.youtube.com\r\n\r\n"
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), out, "m.youtube.com", pool(), inject) } catch (_: Throwable) {} }
        th.join(30_000); assertFalse(th.isAlive)
        return Out(out.toByteArray())
    }
    private fun gz(b: ByteArray): ByteArray { val o = ByteArrayOutputStream(); GZIPOutputStream(o).use { it.write(b) }; return o.toByteArray() }

    private val CSP = listOf(
        "Content-Security-Policy: script-src 'unsafe-eval' 'self' 'unsafe-inline' https://*.youtube.com https://*.google.com",
        "Content-Security-Policy: require-trusted-types-for 'script'",
        "Content-Security-Policy: base-uri 'self';object-src 'none';script-src 'report-sample' 'nonce-Tbpyiq0SOW_mgPOX3Ds3Mg' 'unsafe-inline' 'strict-dynamic' https: http: 'unsafe-eval'",
        "Content-Security-Policy-Report-Only: img-src https://*.ytimg.com",
        "Alt-Svc: h3=\":443\"; ma=2592000")

    /** ~646 KB document like the real one: nonce'd inline scripts, one real </head>. */
    private fun bigDoc(headJs: String = ""): String {
        val sb = StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><script nonce=\"Tbpyiq0SOW_mgPOX3Ds3Mg\">var a=1;$headJs</script></head><body>")
        val chunk = "<script nonce=\"Tbpyiq0SOW_mgPOX3Ds3Mg\">var ytInitialData={\"x\":\"" + "é".repeat(100) + "\"};</script>\n"
        while (sb.length < 646_000) sb.append(chunk)
        return sb.append("</body></html>").toString()
    }
    private fun serve(headers: List<String>, body: ByteArray, chunked: Boolean = false) {
        respond = {
            val h = StringBuilder("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n")
            headers.forEach { h.append(it).append("\r\n") }
            val bo = ByteArrayOutputStream()
            if (chunked) {
                h.append("Transfer-Encoding: chunked\r\n\r\n"); bo.write(h.toString().toByteArray())
                var i = 0
                while (i < body.size) { val n = minOf(9000, body.size - i); bo.write("${n.toString(16)}\r\n".toByteArray()); bo.write(body, i, n); bo.write("\r\n".toByteArray()); i += n }
                bo.write("0\r\n\r\n".toByteArray())
            } else { h.append("Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"); bo.write(h.toString().toByteArray()); bo.write(body) }
            bo.toByteArray()
        }
    }

    @Test fun threeCspHeadersAndReportOnlyAreDroppedAndGzipBodyIsInjectedOnce() {
        val doc = bigDoc(); assertTrue(doc.toByteArray().size > 640_000)
        serve(CSP + "Content-Encoding: gzip", gz(doc.toByteArray()))
        val o = fetch()
        assertTrue(o.head.startsWith("HTTP/1.1 200"))
        assertEquals(emptyList<String>(), o.headers("content-security-policy"))
        assertEquals(emptyList<String>(), o.headers("content-security-policy-report-only"))
        assertEquals(listOf("clear"), o.headers("alt-svc"))
        assertEquals(listOf("identity"), o.headers("content-encoding"))
        assertEquals(listOf("chunked"), o.headers("transfer-encoding"))
        assertEquals(emptyList<String>(), o.headers("content-length"))
        assertEquals(1, Regex("id=\"ytf-js\"").findAll(o.body).count())
        assertEquals(1, Regex("id=\"ytf-css\"").findAll(o.body).count())
        assertTrue(o.body.indexOf("id=\"ytf-js\"") < o.body.indexOf("</head>"))
        assertEquals(doc.toByteArray().size + PAYLOAD.toByteArray().size, o.bodyBytes.size)
        assertEquals(doc, o.body.replace(PAYLOAD, ""))
    }

    @Test fun chunkedGzipBodyIsDecodedToo() {
        val doc = bigDoc()
        serve(CSP + "Content-Encoding: gzip", gz(doc.toByteArray()), chunked = true)
        val o = fetch()
        assertEquals(1, Regex("id=\"ytf-js\"").findAll(o.body).count())
        assertEquals(listOf("chunked"), o.headers("transfer-encoding"))
        assertEquals(emptyList<String>(), o.headers("content-length"))
    }

    @Test fun headCloseInsideAJsStringBeforeTheRealTagDoesNotTakeTheMarker() {
        val doc = bigDoc(headJs = "var s='<div></head></div>';var t=\"</HEAD>\";")
        serve(CSP + "Content-Encoding: gzip", gz(doc.toByteArray()))
        val o = fetch()
        val body = o.body
        assertEquals(1, Regex("id=\"ytf-js\"").findAll(body).count())
        // the JS literals stay intact
        assertTrue(body.contains("var s='<div></head></div>';var t=\"</HEAD>\";"))
        // the payload sits after the head script, right before the real closing tag
        val realClose = body.indexOf("</head><body>")
        assertTrue(realClose > 0)
        val m = body.indexOf("id=\"ytf-css\"")
        assertTrue("marker must be after the inline head script", m > body.indexOf("var t=\"</HEAD>\";"))
        assertTrue(m < realClose)
    }

    @Test fun pageWithoutHeadCloseGetsThePayloadOnce() {
        serve(CSP, "<html><body>hi</body></html>".toByteArray())
        val o = fetch()
        assertEquals(1, Regex("id=\"ytf-js\"").findAll(o.body).count())
        assertTrue(o.body.endsWith("<html><body>hi</body></html>"))
    }

    @Test fun contentLengthCountsUtf8BytesNotChars() {
        serve(CSP, "<html><head></head><body>${"Việt Nam ".repeat(50)}</body></html>".toByteArray())
        val o = fetch()
        assertEquals(listOf("chunked"), o.headers("transfer-encoding"))
        assertTrue(o.bodyBytes.size > o.body.length)
    }

    @Test fun brotliBodyPassesThroughUntouchedWithItsEncoding() {
        val raw = byteArrayOf(0x1b, 0x03, 0x00, 0x11, 0x22, 0x33)
        serve(CSP + "Content-Encoding: br", raw)
        val o = fetch()
        assertEquals(listOf("br"), o.headers("content-encoding"))
        assertArrayEquals(raw, o.bodyBytes)
        assertEquals(emptyList<String>(), o.headers("content-security-policy"))
    }
}
