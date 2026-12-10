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
import java.io.OutputStream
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

/* Upgrade and slow origins through the MITM relay (lane/proxy-ws, not yet run). YouTube's live features are
   long-polled /youtubei POSTs, not WebSockets, so an Upgrade to a MITM'd host is answered 501 + close and the
   origin is never contacted; a subresource body that stalls past the origin read timeout is cut without garbage,
   while a slow drip inside the timeout arrives whole. */
class WsUpgradeTimeoutTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val heads = CopyOnWriteArrayList<String>()
    @Volatile private var writer: (OutputStream) -> Unit = { }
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
                            try { writer(ssl.outputStream); ssl.outputStream.flush() } catch (_: Exception) {}
                            break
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
    private fun pool(readTimeoutMs: Int = 2000) = TrackedPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = readTimeoutMs, recheckAfterMs = 1000)
    private val injector = HtmlProcessor { h, _, _ -> h }
    private fun relay(req: String, timeout: Int = 2000): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, host, pool(timeout), injector) } catch (e: Throwable) { err = e } }
        th.join(25_000); assertFalse("relay ends", th.isAlive); assertNull(err)
        return out.toByteArray()
    }
    private fun req(line: String, vararg h: String) = line + "\r\nHost: $host\r\n" + h.joinToString("") { it + "\r\n" } + "\r\n"
    private fun text(b: ByteArray) = String(b, Charsets.ISO_8859_1)

    /* ---------- Upgrade ---------- */
    @Test fun websocketUpgradeGets501AndOriginIsUntouched() {
        val r = relay(req("GET /youtubei/v1/live_chat/ws HTTP/1.1", "Upgrade: websocket", "Connection: Upgrade", "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==", "Sec-WebSocket-Version: 13"))
        val s = text(r)
        assertTrue(s, s.startsWith("HTTP/1.1 501"))
        assertTrue(s, s.contains("Connection: close"))
        assertTrue("origin never contacted", heads.isEmpty())
    }
    @Test fun connectionHeaderUpgradeAloneGets501() {
        val r = relay(req("GET /watch?v=x HTTP/1.1", "Connection: keep-alive, Upgrade"))
        assertTrue(text(r).startsWith("HTTP/1.1 501"))
        assertTrue("origin never contacted", heads.isEmpty())
    }

    /* ---------- origin read timeout on a streamed subresource ---------- */
    private fun staged(cl: Int, p1: String, p2: String, pauseMs: Long): (OutputStream) -> Unit = { o ->
        o.write(("HTTP/1.1 200 OK\r\nContent-Type: video/mp4\r\nContent-Length: $cl\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
        o.write(p1.toByteArray(Charsets.ISO_8859_1)); o.flush()
        Thread.sleep(pauseMs)
        try { o.write(p2.toByteArray(Charsets.ISO_8859_1)); o.flush() } catch (_: Exception) {}
    }
    @Test fun originStallPastReadTimeoutCutsCleanly() {
        writer = staged(17, "PART-ONE-", "PART-TWO", 1500)
        val r = text(relay(req("GET /videoplayback?id=1 HTTP/1.1", "Sec-Fetch-Dest: video"), timeout = 500))
        assertTrue(r, r.contains("PART-ONE-"))
        assertFalse(r, r.contains("PART-TWO"))
        assertFalse("no terminal chunk frames the cut body", r.endsWith("0\r\n\r\n"))
    }
    @Test fun slowDripInsideReadTimeoutCompletes() {
        writer = staged(17, "PART-ONE-", "PART-TWO", 150)
        val r = text(relay(req("GET /videoplayback?id=2 HTTP/1.1", "Sec-Fetch-Dest: video"), timeout = 3000))
        val body = r.substringAfter("\r\n\r\n")
        assertEquals("PART-ONE-PART-TWO", body)
    }
}
