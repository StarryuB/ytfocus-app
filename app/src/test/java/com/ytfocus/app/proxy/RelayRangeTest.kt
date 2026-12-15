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
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*
import kotlin.concurrent.thread

/* Range/206 media and concurrent failure diagnostics through Http1.relay (review of 1.34): what Accept-Encoding the origin sees, that a br answer to a
   relayed subresource arrives byte for byte, and what a stale pooled socket plus a failing retry ends in. */
class RelayRangeTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val heads = CopyOnWriteArrayList<String>()
    @Volatile private var respond: (String) -> ByteArray? = { null }   /* null: hang up without answering */
    @Volatile private var running = true
    private val host = "www.youtube.com"

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$host")
        val t = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(t), Date(t - 60000), Date(t + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, host)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        serverCtx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (_: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        while (true) {
                            val head = readHead(inp) ?: break
                            heads += head
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                            var got = 0; val b = ByteArray(len); while (got < len) { val r = inp.read(b, got, len - got); if (r < 0) break; got += r }
                            val ans = respond(head) ?: break
                            ssl.outputStream.write(ans); ssl.outputStream.flush()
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
    private fun pool(recheckMs: Long = 1_000) = TrackedPool(
        protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 2000, recheckAfterMs = recheckMs)
    private val injector = HtmlProcessor { h, _, _ -> h.replace("</head>", "<!--INJ--></head>") }
    private fun relay(p: OriginPool, req: String): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, p, injector) } catch (e: Throwable) { err = e } }
        th.join(20_000); assertFalse("relay ends", th.isAlive); assertNull(err)
        return out.toByteArray()
    }
    private fun reqHdr(head: String, n: String) = head.split("\r\n").drop(1).firstOrNull { it.startsWith("$n:", true) }?.substringAfter(':')?.trim()
    private fun req(line: String, vararg h: String) = line + "\r\nHost: $host\r\n" + h.joinToString("") { it + "\r\n" } + "\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)

    private fun media(size: Int) = ByteArray(size) { (it * 131 + 17).toByte() }
    private fun hdrOf(out: ByteArray, n: String) = text(out).substringBefore("\r\n\r\n").split("\r\n").drop(1).firstOrNull { it.startsWith("$n:", true) }?.substringAfter(':')?.trim()
    private fun tail(out: ByteArray, n: Int) = out.copyOfRange(out.size - n, out.size)

    private fun partial(enc: String?, ctype: String, body: ByteArray, range: String = "bytes 1000-${999 + body.size}/9999999") {
        respond = { ("HTTP/1.1 206 Partial Content\r\nContent-Type: $ctype\r\nContent-Range: $range\r\n" +
            (if (enc != null) "Content-Encoding: $enc\r\n" else "") + "Accept-Ranges: bytes\r\nContent-Length: ${body.size}\r\n\r\n").toByteArray() + body }
    }

    @Test fun rangeVideoIsPassedThroughWithStatusRangeAndBytes() {
        val body = media(300_000); partial(null, "video/mp4", body)
        val out = relay(pool(), req("GET /videoplayback?id=1 HTTP/1.1", "Accept-Encoding: identity", "Range: bytes=1000-", "Sec-Fetch-Dest: video"))
        assertEquals("bytes=1000-", reqHdr(heads.single(), "Range"))
        assertEquals("identity", reqHdr(heads.single(), "Accept-Encoding"))
        assertTrue(text(out).startsWith("HTTP/1.1 206"))
        assertEquals("bytes 1000-300999/9999999", hdrOf(out, "Content-Range"))
        assertEquals("300000", hdrOf(out, "Content-Length"))
        assertTrue(tail(out, body.size).contentEquals(body))
    }
    @Test fun brAndZstdMediaAreNotDecodedAndKeepTheirEncodingHeader() {
        for (enc in listOf("br", "zstd")) {
            heads.clear()
            val body = media(50_000); partial(enc, "video/mp4", body)
            val out = relay(pool(), req("GET /videoplayback?id=2 HTTP/1.1", "Accept-Encoding: gzip, deflate, br, zstd", "Range: bytes=1000-", "Sec-Fetch-Dest: video"))
            assertEquals(enc, "gzip, deflate, br, zstd", reqHdr(heads.single(), "Accept-Encoding"))
            assertEquals(enc, enc, hdrOf(out, "Content-Encoding"))
            assertEquals(enc, "bytes 1000-50999/9999999", hdrOf(out, "Content-Range"))
            assertTrue(enc, tail(out, body.size).contentEquals(body))
        }
    }
    @Test fun audioRangeSameAsVideo() {
        val body = media(70_000); partial("br", "audio/webm", body)
        val out = relay(pool(), req("GET /videoplayback?id=3 HTTP/1.1", "Accept-Encoding: br", "Range: bytes=0-", "Sec-Fetch-Dest: audio"))
        assertTrue(text(out).startsWith("HTTP/1.1 206")); assertTrue(tail(out, body.size).contentEquals(body))
    }
    @Test fun bigMediaChunkOf3MbArrivesIntact() {
        val body = media(3 * 1024 * 1024); partial(null, "video/mp4", body)
        val out = relay(pool(), req("GET /videoplayback?id=4 HTTP/1.1", "Range: bytes=0-", "Sec-Fetch-Dest: video"))
        assertEquals(body.size.toString(), hdrOf(out, "Content-Length"))
        assertTrue(tail(out, body.size).contentEquals(body))
    }
    @Test fun rangeMissOn416IsPassedThrough() {
        respond = { "HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */100\r\nContent-Length: 0\r\n\r\n".toByteArray() }
        val out = relay(pool(), req("GET /videoplayback?id=5 HTTP/1.1", "Range: bytes=500-", "Sec-Fetch-Dest: video"))
        assertTrue(text(out).startsWith("HTTP/1.1 416")); assertEquals("bytes */100", hdrOf(out, "Content-Range"))
    }
    /** [guard] Accept-Ranges is not in SKIP_RESP (Http1.kt:20-24): the origin's advertisement reaches the browser,
     *  so the media element knows it can seek. */
    @Test fun acceptRangesAdvertisementReachesTheClient() {
        val body = media(10_000); partial(null, "video/mp4", body)
        val out = relay(pool(), req("GET /videoplayback?id=7 HTTP/1.1", "Range: bytes=1000-", "Sec-Fetch-Dest: video"))
        assertEquals("bytes", hdrOf(out, "Accept-Ranges"))
    }
    /** [guard] If-Range/Range are dropped only on a rewritable document GET (Http1.kt:1071-1081). A media request is
     *  never rewritten, so both validators pass through and the origin decides between 206 and 200 (RFC 9110 13.1.5). */
    @Test fun ifRangeAndRangeOnAMediaRequestReachTheOrigin() {
        val body = media(10_000); partial(null, "video/mp4", body)
        heads.clear()
        relay(pool(), req("GET /videoplayback?id=8 HTTP/1.1", "Range: bytes=1000-", "If-Range: \"v9\"", "Sec-Fetch-Dest: video"))
        assertEquals("bytes=1000-", reqHdr(heads.single(), "Range"))
        assertEquals("\"v9\"", reqHdr(heads.single(), "If-Range"))
    }

    @Test fun htmlTypedBrAnswerTo206IsNotRewritten() {
        val body = media(2_000); partial("br", "text/html", body)
        val out = relay(pool(), req("GET /videoplayback?id=6 HTTP/1.1", "Accept-Encoding: br", "Range: bytes=1000-", "Sec-Fetch-Dest: video"))
        assertTrue(text(out).startsWith("HTTP/1.1 206")); assertEquals("br", hdrOf(out, "Content-Encoding"))
        assertTrue(tail(out, body.size).contentEquals(body))
    }
    @Test fun concurrentFailuresLeaveAWellFormedLastFailureAndNeverThrow() {
        respond = { null }
        val p = pool()
        val errs = CopyOnWriteArrayList<String>()
        val ts = (1..8).map { thread {
            try { assertTrue(text(relay(p, req("GET /feed$it HTTP/1.1", "Sec-Fetch-Dest: document"))).startsWith("HTTP/1.1 502")) }
            catch (e: Throwable) { errs += e.toString() }
        } }
        ts.forEach { it.join(30_000) }
        assertTrue(errs.toString(), errs.isEmpty())
        val lf = Http1.lastFailure
        assertTrue(lf, Regex("^[\\w.$]+: .*attempt=\\d pooled=(true|false) responseStarted=(true|false) t=\\d+$", RegexOption.DOT_MATCHES_ALL).containsMatchIn(lf) || Regex("^[\\w.$]+: ").containsMatchIn(lf) && lf.contains("attempt="))
        assertTrue("every GET was tried at least twice: ${heads.size}", heads.size >= 16)
    }
}
