package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * lane/srvout-guard. Http1.relay writes the request head and a small buffered body to the origin (srvOut) with no StallGuardOut; only the streamed body has one.
 * Origin here: completes the TLS handshake, then never reads. Both socket buffers are 4 KiB (client send buffer through newSocket, server receive buffer before bind),
 * the request is about 90 KiB (head near MAX_HEAD_BYTES, plus a 30 KiB body below SMALL_BODY), so the write cannot fit.
 * Expect: relay ends (clean 502, a POST is not replayed) within uploadIdleMs (scaled, 600 ms here) + two Watch sweeps + slack.
 * Label: uniformity, evidence: code read. No rig capture of an origin that stops reading. RED on the commit with this test only, GREEN with the guard. NOT COMPILED, NOT RUN.
 */
class SrvOutStallTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private var server: ServerSocket? = null
    private val held = java.util.Collections.synchronizedList(ArrayList<Socket>())
    @After fun down() { ProxyTestPools.closeAll(); held.forEach { try { it.close() } catch (_: Exception) {} }; try { server?.close() } catch (_: Exception) {} }

    @Test fun anOriginThatNeverReadsEndsTheRequestWriteWithinTheStallLimit() {
        val san = "www.youtube.com"
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san"); val now = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(now), Date(now - 60000), Date(now + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val serverCtx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val clientCtx = SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }

        val ss = ServerSocket().also { it.receiveBufferSize = 4096; it.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0)) }.also { server = it }
        thread(isDaemon = true) {
            try {
                val raw = ss.accept().also { held.add(it) }
                val ssl = serverCtx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                ssl.useClientMode = false; ssl.startHandshake()   /* connected and trusted, then silent: no read */
            } catch (_: Exception) {}
        }
        val pool = TrackedPool(
            protect = {},
            route = { _, _ -> InetSocketAddress("127.0.0.1", ss.localPort) },
            sslFactory = { clientCtx.socketFactory },
            newSocket = { Socket().also { it.sendBufferSize = 4096 } }
        )
        val pad = "a".repeat(1000)
        val head = StringBuilder("POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: 30000\r\n")
        for (i in 0 until 60) head.append("X-Pad-$i: $pad\r\n")   /* about 60 KiB of headers, under MAX_HEAD_BYTES (64 KiB) */
        val req = head.append("\r\n").toString() + "b".repeat(30_000)
        val stallMs = com.ytfocus.app.Slow.ms(600)
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread(isDaemon = true) {
            try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, san, pool, HtmlProcessor { h, _, _ -> h }, Http1.Limits(uploadIdleMs = stallMs)) } catch (e: Throwable) { err = e }
        }
        val limit = stallMs + 2 * 1000 + com.ytfocus.app.Slow.ms(5_000)
        th.join(limit)
        val ms = System.currentTimeMillis() - t0
        val alive = th.isAlive
        if (alive) { held.forEach { try { it.close() } catch (_: Exception) {} }; th.join(5_000) }   /* free the writer so the test ends */
        assertFalse("relay still blocked after $ms ms: the request head/body write to the origin has no StallGuardOut (err=$err)", alive)
        assertNull("relay ends by itself, no exception: $err", err)
        assertTrue("the browser got a clean answer, not silence: '${String(out.toByteArray(), Charsets.ISO_8859_1).take(40)}'", String(out.toByteArray(), Charsets.ISO_8859_1).startsWith("HTTP/1.1 502"))
    }
}
