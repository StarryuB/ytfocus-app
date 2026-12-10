package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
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
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

/**
 * Test helper (lane/red-5, base a042f15). A fake TLS origin for www.youtube.com plus a relay() that runs Http1.relay against it.
 * Copied in shape from ProxyFailureInjectionTest (same OriginPool wiring). [handler] gets the TLS socket, the request head and the request body,
 * and writes one answer. SYNTHETIC: no real YouTube traffic. Not compiled or run by the author.
 */
internal class FakeTlsOrigin(private val handler: (SSLSocket, String, ByteArray) -> Unit) : AutoCloseable {
    private val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val serverCtx: SSLContext
    private val clientCtx: SSLContext
    @Volatile private var running = true
    val hits = AtomicInteger()

    init {
        val san = "www.youtube.com"
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san")
        val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        serverCtx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        ssl.useClientMode = false
                        val inp = BufferedInputStream(ssl.inputStream)
                        while (true) {
                            val head = readHead(inp) ?: break
                            val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                            val body = ByteArray(len); var got = 0
                            while (got < len) { val r = inp.read(body, got, len - got); if (r < 0) break; got += r }
                            hits.incrementAndGet()
                            handler(ssl, head, body)
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }

    fun pool(handshakeMs: Long = ORIGIN_HANDSHAKE_MS) = OriginPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { clientCtx.socketFactory },
        readTimeoutMs = 20_000,
        handshakeMs = handshakeMs
    )

    /** Runs one request through Http1.relay (identity HTML injector) and returns every byte the browser would receive. */
    fun relay(req: String, timeoutMs: Long = 60_000): ByteArray {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val p = pool()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", p, HtmlProcessor { h, _, _ -> h }) } catch (e: Throwable) { err = e } }
        th.join(timeoutMs)
        if (th.isAlive) throw AssertionError("relay did not end within $timeoutMs ms")
        err?.let { throw AssertionError("relay threw: $it") }
        return out.toByteArray()
    }

    override fun close() { running = false; try { server.close() } catch (_: Exception) {} }

    companion object {
        /** One answer with a Content-Length body. [encoding] adds Content-Encoding. */
        fun respond(s: SSLSocket, ctype: String, body: ByteArray, encoding: String? = null) {
            val o = s.outputStream
            o.write(("HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\n" + (if (encoding != null) "Content-Encoding: $encoding\r\n" else "") + "Content-Length: ${body.size}\r\n\r\n").toByteArray())
            var p = 0
            while (p < body.size) { val n = minOf(64 * 1024, body.size - p); o.write(body, p, n); p += n }
            o.flush()
        }
        /** One answer in chunked framing, no Content-Length. */
        fun respondChunked(s: SSLSocket, ctype: String, body: ByteArray) {
            val o = s.outputStream
            o.write("HTTP/1.1 200 OK\r\nContent-Type: $ctype\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray())
            var p = 0
            while (p < body.size) {
                val n = minOf(64 * 1024, body.size - p)
                o.write((Integer.toHexString(n) + "\r\n").toByteArray()); o.write(body, p, n); o.write("\r\n".toByteArray()); p += n
            }
            o.write("0\r\n\r\n".toByteArray()); o.flush()
        }
    }
}
