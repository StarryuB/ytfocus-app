package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Assume
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.cert.X509Certificate
import javax.net.ssl.*

/* lane/tls-edge-oracle. The browser-facing TLS of mitmServe, driven by two SSLEngines in memory (no sockets): server = Certs.serverContext(host) with mitmProtocols,
   exactly what MitmSession sets up. Oracle: RFC 5246 6.2.1 (a handshake message may span records, a record may be any size up to 2^14), RFC 6066 3 (SNI optional, never an IP literal),
   RFC 7301 (server without an ALPN selection => no ALPN extension => the client speaks HTTP/1.1), RFC 8446 (TLS 1.3 only client), RFC 5077/5246 7.4.1.2 (session resumption).
   No product gap was found by reading; these are pins. NOT COMPILED, NOT RUN. */
class TlsEdgeOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ca: CaMaterial by lazy { val d = File.createTempFile("ytfca", "").let { it.delete(); it.mkdirs(); it }; generateCa(d, File(d, "k"), File(d, "c")) }

    private class Peer(val e: SSLEngine) { var acc = ByteArray(0) }

    private fun clientCtx(): SSLContext {
        val ts = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setCertificateEntry("ca", ca.cert) }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(ts) }
        return SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
    }

    private fun client(ctx: SSLContext, peerHost: String, protocols: Array<String>? = null, alpn: Array<String>? = null, verifyHost: Boolean = false): SSLEngine {
        val e = ctx.createSSLEngine(peerHost, 443)
        e.useClientMode = true
        if (protocols != null) e.enabledProtocols = protocols
        val p = e.sslParameters
        if (verifyHost) p.endpointIdentificationAlgorithm = "HTTPS"
        if (alpn != null) p.applicationProtocols = alpn
        e.sslParameters = p
        return e
    }

    private fun server(certs: Certs, host: String): SSLEngine {
        val e = certs.serverContext(host).createSSLEngine()
        e.useClientMode = false
        e.enabledProtocols = mitmProtocols(e.supportedProtocols)
        return e
    }

    private fun tasks(e: SSLEngine) { while (true) { val t = e.delegatedTask ?: break; t.run() } }

    private fun drain(e: SSLEngine): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            tasks(e)
            if (e.handshakeStatus != SSLEngineResult.HandshakeStatus.NEED_WRAP) break
            val buf = ByteBuffer.allocate(maxOf(e.session.packetBufferSize, 17 * 1024))   /* a pre-handshake session may report 0: floor at one max TLS record */
            val r = e.wrap(ByteBuffer.allocate(0), buf)
            buf.flip(); val b = ByteArray(buf.remaining()); buf.get(b); out.write(b)
            if (r.status == SSLEngineResult.Status.CLOSED) break
        }
        return out.toByteArray()
    }

    private fun feed(p: Peer, bytes: ByteArray) {
        p.acc += bytes
        while (true) {
            tasks(p.e)
            if (p.acc.isEmpty() && p.e.handshakeStatus.name != "NEED_UNWRAP_AGAIN") break
            val inb = ByteBuffer.wrap(p.acc)
            val dst = ByteBuffer.allocate(maxOf(p.e.session.applicationBufferSize, 17 * 1024))
            val r = p.e.unwrap(inb, dst)
            p.acc = p.acc.copyOfRange(r.bytesConsumed(), p.acc.size)
            if (r.status == SSLEngineResult.Status.BUFFER_UNDERFLOW || r.status == SSLEngineResult.Status.CLOSED) break
            if (r.bytesConsumed() == 0 && r.bytesProduced() == 0 && p.e.handshakeStatus.name != "NEED_UNWRAP_AGAIN") break
        }
    }

    /** Runs the handshake to the end. [firstFlight] re-cuts the client's first flight (the ClientHello) into the pieces the server is fed one by one. */
    private fun handshake(c: SSLEngine, s: SSLEngine, firstFlight: (ByteArray) -> List<ByteArray> = { listOf(it) }) {
        val cp = Peer(c); val sp = Peer(s)
        c.beginHandshake(); s.beginHandshake()
        for (i in 0 until 60) {
            val cb = drain(c)
            for (piece in (if (i == 0) firstFlight(cb) else listOf(cb))) feed(sp, piece)   /* feed even an empty flight: an overflow round may have left bytes in acc that only a retry moves */
            val sb = drain(s)
            feed(cp, sb)
            if (i > 0 && c.handshakeStatus == SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING && s.handshakeStatus == SSLEngineResult.HandshakeStatus.NOT_HANDSHAKING) return
        }
        fail("handshake did not finish: client=${c.handshakeStatus} server=${s.handshakeStatus}")
    }

    /** Re-frames the handshake records of [b] so that no record carries more than [k] bytes (one handshake message then spans several records). */
    private fun reframe(b: ByteArray, k: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        var i = 0
        while (i + 5 <= b.size) {
            val type = b[i].toInt() and 255
            val len = ((b[i + 3].toInt() and 255) shl 8) or (b[i + 4].toInt() and 255)
            val end = minOf(i + 5 + len, b.size)
            if (type == 22) {
                var o = i + 5
                while (o < end) {
                    val n = minOf(k, end - o)
                    out += byteArrayOf(b[i], b[i + 1], b[i + 2], (n shr 8).toByte(), n.toByte()) + b.copyOfRange(o, o + n)
                    o += n
                }
            } else out += b.copyOfRange(i, end)
            i = end
        }
        return out
    }

    private fun peerSan(c: SSLEngine): List<String> = ((c.session.peerCertificates[0] as X509Certificate).subjectAlternativeNames ?: emptyList()).map { it[1].toString() }

    /* ---- fragmented / dribbled ClientHello ---- */

    @Test fun clientHelloSpanningManySmallRecordsCompletesOnBothProtocols() {
        for (proto in listOf("TLSv1.2", "TLSv1.3")) {
            val certs = Certs(ca); val cc = clientCtx()
            val c = client(cc, "www.youtube.com", arrayOf(proto), verifyHost = true)
            Assume.assumeTrue("$proto not supported here", proto in c.supportedProtocols)
            val s = server(certs, "www.youtube.com")
            for (k in listOf(1, 5, 37)) {
                val c2 = client(cc, "www.youtube.com", arrayOf(proto), verifyHost = true)
                handshake(c2, server(certs, "www.youtube.com")) { reframe(it, k) }
                assertEquals("$proto k=$k", proto, c2.session.protocol)
            }
            handshake(c, s)
            assertEquals(proto, s.session.protocol)
        }
    }

    @Test fun clientHelloDribbledOneByteAtATimeCompletes() {
        val certs = Certs(ca)
        val c = client(clientCtx(), "m.youtube.com", verifyHost = true)
        handshake(c, server(certs, "m.youtube.com")) { b -> b.map { byteArrayOf(it) } }
        assertEquals(listOf("m.youtube.com"), peerSan(c))
    }

    /* ---- SNI: absent, an IP literal, or not the CONNECT host ---- */

    @Test fun noSniFromAnIpLiteralStillGetsTheLeafOfTheConnectHost() {
        val certs = Certs(ca)
        val c = client(clientCtx(), "203.0.113.7")
        val s = server(certs, "www.youtube.com")
        handshake(c, s)
        assertTrue("an IP literal is never sent as SNI (RFC 6066 3)", (s.session as ExtendedSSLSession).requestedServerNames.isEmpty())
        assertEquals(listOf("www.youtube.com"), peerSan(c))
    }

    @Test fun sniThatDiffersFromTheConnectHostDoesNotChangeTheLeaf() {
        val certs = Certs(ca)
        val c = client(clientCtx(), "evil.example")
        handshake(c, server(certs, "www.youtube.com"))
        assertEquals("the leaf follows the CONNECT authority, as MitmSession documents", listOf("www.youtube.com"), peerSan(c))
        /* a client that checks the name sees a mismatch and refuses */
        val strict = client(clientCtx(), "evil.example", verifyHost = true)
        try { handshake(strict, server(certs, "www.youtube.com")); fail("host name check must fail") } catch (e: SSLException) { /* expected */ }
    }

    /* ---- ALPN: the proxy never selects a protocol, so Chrome falls back to HTTP/1.1 ---- */

    @Test fun h2OfferGetsNoAlpnAnswer() {
        for (offer in listOf(arrayOf("h2"), arrayOf("h2", "http/1.1"), arrayOf("http/1.1"))) {
            val certs = Certs(ca)
            val c = client(clientCtx(), "www.youtube.com", alpn = offer, verifyHost = true)
            val s = server(certs, "www.youtube.com")
            handshake(c, s)
            assertEquals("server selected '${s.applicationProtocol}' for ${offer.toList()}", "", s.applicationProtocol ?: "")
            assertEquals("client sees no ALPN answer for ${offer.toList()}", "", c.applicationProtocol ?: "")
        }
    }

    @Test fun noMainSourceSelectsAnAlpnProtocol() {
        fun src(n: String) = listOf("src/main/java/com/ytfocus/app/proxy/$n", "app/src/main/java/com/ytfocus/app/proxy/$n").map(::File).first { it.exists() }.readText()
        for (n in listOf("MitmSession.kt", "Certs.kt", "ProxyServer.kt"))
            for (k in listOf("applicationProtocols", "setApplicationProtocols", "ApplicationProtocolSelector", "alpnProtocols"))
                assertFalse("$n sets ALPN ($k): the relay only speaks HTTP/1.1", src(n).contains(k))
    }

    /* ---- protocol versions ---- */

    @Test fun tls13OnlyClientIsServedWithTls13() {
        val certs = Certs(ca)
        val c = client(clientCtx(), "www.youtube.com", arrayOf("TLSv1.3"), verifyHost = true)
        Assume.assumeTrue("TLSv1.3 not supported here", "TLSv1.3" in c.supportedProtocols)
        handshake(c, server(certs, "www.youtube.com"))
        assertEquals("TLSv1.3", c.session.protocol)
    }

    @Test fun tls11OnlyClientIsRefused() {
        val certs = Certs(ca)
        val c = client(clientCtx(), "www.youtube.com", arrayOf("TLSv1.1"))
        try { handshake(c, server(certs, "www.youtube.com")); fail("TLS 1.1 must not complete") } catch (e: SSLException) { /* expected */ }
    }

    /* ---- session resumption ---- */

    @Test fun tls12SessionResumesOnTheSameHostAndNeverAcrossHosts() {
        val certs = Certs(ca); val cc = clientCtx()
        val first = client(cc, "www.youtube.com", arrayOf("TLSv1.2"))
        handshake(first, server(certs, "www.youtube.com"))
        val id1 = first.session.id.toList()
        assertTrue("a session id was issued", id1.isNotEmpty())
        val again = client(cc, "www.youtube.com", arrayOf("TLSv1.2"))
        handshake(again, server(certs, "www.youtube.com"))
        assertEquals("same host: the cached context resumes the session", id1, again.session.id.toList())
        /* same client cache entry offered to the context of another host: a full handshake, and that host's leaf */
        val other = client(cc, "www.youtube.com", arrayOf("TLSv1.2"))
        handshake(other, server(certs, "m.youtube.com"))
        assertNotEquals("another host's context must not resume it", id1, other.session.id.toList())
        assertEquals(listOf("m.youtube.com"), peerSan(other))
    }

    /* ---- names ---- */

    @Test fun punycodeHostGetsALeafItsOwnNameChecksAgainst() {
        val certs = Certs(ca)
        val h = "xn--80ak6aa92e.youtube.com"
        val c = client(clientCtx(), h, verifyHost = true)
        handshake(c, server(certs, h))
        assertEquals(listOf(h), peerSan(c))
    }

    @Test fun caseAndTrailingDotShareOneLeafContext() {
        val certs = Certs(ca)
        val a = certs.serverContext("WWW.YouTube.com.")
        val b = certs.serverContext("www.youtube.com")
        assertSame(a, b)
        assertEquals(1, certs.forgedCount.get())
    }
}
