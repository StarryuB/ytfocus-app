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

/* End to end through Http1.relay (review of 1.34): what Accept-Encoding the origin sees, that a br answer to a
   relayed subresource arrives byte for byte, and what a stale pooled socket plus a failing retry ends in. */
class RelayAcceptEncodingTest {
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

    @Test fun brScriptIsRelayedByteForByteAndOriginSawTheBrowserList() {
        val body = ByteArray(3000) { (it * 31 + 7).toByte() }   /* stands for a brotli stream: arbitrary bytes */
        respond = { ("HTTP/1.1 200 OK\r\nContent-Type: text/javascript\r\nContent-Encoding: br\r\nContent-Length: ${body.size}\r\n\r\n").toByteArray() + body }
        val out = relay(pool(), req("GET /s/player/a.js HTTP/1.1", "Accept-Encoding: gzip, deflate, br, zstd", "Sec-Fetch-Dest: script"))
        assertEquals("gzip, deflate, br, zstd", reqHdr(heads.single(), "Accept-Encoding"))
        val t = text(out)
        assertTrue(t.substringBefore("\r\n\r\n"), t.substringBefore("\r\n\r\n").contains("Content-Encoding: br", true))
        assertTrue("body intact", out.copyOfRange(out.size - body.size, out.size).contentEquals(body))
    }
    @Test fun documentAsksGzipOnlyAndIsRewritten() {
        val page = "<html><head></head><body>x</body></html>"
        respond = { ("HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nContent-Length: ${page.length}\r\n\r\n$page").toByteArray() }
        val out = relay(pool(), req("GET /feed HTTP/1.1", "Accept-Encoding: gzip, deflate, br, zstd", "Sec-Fetch-Dest: document"))
        assertEquals("gzip, identity", reqHdr(heads.single(), "Accept-Encoding"))
        assertTrue(text(out).contains("<!--INJ-->"))
    }
    @Test fun youtubeiPostAsksGzipOnlyEvenWithScriptDest() {
        respond = { "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 2\r\n\r\n{}".toByteArray() }
        relay(pool(), req("POST /youtubei/v1/search HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script", "Content-Length: 2") + "{}")
        assertEquals("gzip, identity", reqHdr(heads.single(), "Accept-Encoding"))
    }
    @Test fun htmlErrorPageWithBrToASubresourceIsNotCorruptedByTheRewrite() {
        val body = ByteArray(500) { (255 - it).toByte() }
        respond = { ("HTTP/1.1 404 Not Found\r\nContent-Type: text/html\r\nContent-Encoding: br\r\nContent-Length: ${body.size}\r\n\r\n").toByteArray() + body }
        val out = relay(pool(), req("GET /s/gone.js HTTP/1.1", "Accept-Encoding: br", "Sec-Fetch-Dest: script"))
        assertTrue(text(out).startsWith("HTTP/1.1 404"))
        assertTrue("br html body passed through intact", out.copyOfRange(out.size - body.size, out.size).contentEquals(body))
    }
    @Test fun staleIdleSocketThenFailingRetryEndsIn502WithDiagnostics() {
        respond = { null }   /* every connection is dropped after the request head */
        val p = pool(recheckMs = 60_000)   /* the idle socket is trusted: it will be tried and fail */
        val (s, _) = p.borrow(host, 443); p.giveBack(host, s)
        val out = relay(p, req("GET /feed HTTP/1.1", "Sec-Fetch-Dest: document"))
        assertTrue(text(out).startsWith("HTTP/1.1 502"))
        val lf = Http1.lastFailure
        assertTrue(lf, lf.contains("attempt=2"))
        assertTrue("origin saw the request on the stale socket and on the fresh one", heads.size >= 2)
    }
    @Test fun staleIdleSocketThenGoodOriginAnswersNormallyAndPoolIsUsableAfter() {
        respond = { "HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\n\r\nok".toByteArray() }
        val p = pool(recheckMs = 60_000)
        val (s, _) = p.borrow(host, 443); s.close()   /* closed locally: unusable, so borrow skips it */
        p.giveBack(host, s)
        assertTrue(text(relay(p, req("GET /a HTTP/1.1"))).startsWith("HTTP/1.1 200"))
        assertTrue(text(relay(p, req("GET /b HTTP/1.1"))).startsWith("HTTP/1.1 200"))
    }
    @Test fun postOnStaleSocketIsNotReplayedAfterTheRetryAlsoFails() {
        respond = { null }
        val out = relay(pool(), req("POST /youtubei/v1/x HTTP/1.1", "Content-Length: 2") + "{}")
        assertTrue(text(out).startsWith("HTTP/1.1 502"))
        assertEquals("a POST is sent once", 1, heads.size)
    }
}
