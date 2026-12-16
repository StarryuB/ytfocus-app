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
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/**
 * Failure injection against the buffered HTTP/1.1 relay: a fake TLS origin misbehaves in one way per
 * connection. What the user sees must be a complete HTTP answer (the real one, or a clean 502 page)
 * within a bounded time, a non-idempotent request must never be sent twice, and the next request must work.
 */
class MitmTlsTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private class Req(val method: String, val path: String, val body: ByteArray)
    private lateinit var server: ServerSocket
    private lateinit var serverCtx: SSLContext
    private lateinit var clientCtx: SSLContext
    private val hits = AtomicInteger()
    private val script = ConcurrentLinkedQueue<(SSLSocket, Req) -> Unit>()
    @Volatile private var running = true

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

    private fun readHead(i: InputStream): String? {
        val b = ByteArrayOutputStream(); var t = 0
        while (b.size() < 70000) { val c = i.read(); if (c < 0) return null; b.write(c); t = (t shl 8) or c; if (t == 0x0D0A0D0A) break }
        return String(b.toByteArray(), Charsets.ISO_8859_1)
    }
    private fun ok(s: SSLSocket, text: String = "ok", keep: Boolean = true) {
        val o = s.outputStream
        o.write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: ${text.length}\r\n${if (keep) "" else "Connection: close\r\n"}\r\n$text".toByteArray()); o.flush()
    }

    @Before fun up() {
        val (s, c) = ctxFor("www.youtube.com"); serverCtx = s; clientCtx = c
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (running) {
                val raw = try { server.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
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
                            val req = Req(line.substringBefore(' '), line.substringAfter(' ').substringBefore(' '), body)
                            if (behavior == null) ok(ssl) else { behavior(ssl, req); break }
                        }
                        try { ssl.close() } catch (_: Exception) {}
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
    }
    @After fun down() { ProxyTestPools.closeAll(); running = false; try { server.close() } catch (_: Exception) {} }

    private fun pool(trustFake: Boolean = true) = TrackedPool(
        protect = {},
        route = { _, _ -> InetSocketAddress("127.0.0.1", server.localPort) },
        sslFactory = { if (trustFake) clientCtx.socketFactory else SSLSocketFactory.getDefault() as SSLSocketFactory },
        readTimeoutMs = 600
    )
    private val injected = AtomicInteger()
    private val injecting = HtmlProcessor { h, _, _ -> injected.incrementAndGet(); h.replace("</head>", "<!--INJ--></head>") }

    private class Out(val bytes: ByteArray, val ms: Long, val threw: Throwable?) {
        val text get() = String(bytes, Charsets.ISO_8859_1)
        val status get() = text.substringBefore("\r\n")
        val body get() = String(clientBody(bytes), Charsets.ISO_8859_1)
    }
    private fun relay(pool: OriginPool, req: String): Out {
        val out = ByteArrayOutputStream(); var err: Throwable? = null
        val t0 = System.currentTimeMillis()
        val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray(Charsets.ISO_8859_1).inputStream()), out, "www.youtube.com", pool, injecting) } catch (e: Throwable) { err = e } }
        th.join(20_000)
        assertFalse("relay must end in bounded time", th.isAlive)
        return Out(out.toByteArray(), System.currentTimeMillis() - t0, err)
    }
    private val get = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
    private fun post(body: String) = "POST /youtubei/v1/comment/create_comment HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Length: ${body.length}\r\n\r\n$body"

    // ---------- the MITM side: browser-facing TLS ----------
    private lateinit var certs: Certs
    private lateinit var mitmSrv: ServerSocket
    private var poolRef: OriginPool? = null
    private val active = AtomicInteger()
    private val mitmErrors = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
    private val nextHost = AtomicInteger()
    private var hostOf: () -> String = { "www.youtube.com" }
    private var handshakeMs = 800

    @Before fun mitmUp() {
        val dir = java.nio.file.Files.createTempDirectory("ytf-ca").toFile()
        certs = Certs(generateCa(dir, java.io.File(dir, "k"), java.io.File(dir, "c")))
        mitmSrv = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        val p = pool(); poolRef = p
        thread(isDaemon = true) {
            while (true) {
                val c = try { mitmSrv.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    active.incrementAndGet()
                    try { mitmServe(c, hostOf(), certs, p, injecting, handshakeMs) } catch (e: Throwable) { mitmErrors.add(e) } finally { try { c.close() } catch (_: Exception) {}; active.decrementAndGet() }
                }
            }
        }
    }
    @After fun mitmDown() { try { mitmSrv.close() } catch (_: Exception) {} }

    private fun trustCa(): SSLContext {
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("ca", certs.caCert) }
        return SSLContext.getInstance("TLS").apply { init(null, TrustManagerFactory.getInstance("PKIX").apply { init(ts) }.trustManagers, null) }
    }
    private val trustAll = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(object : X509TrustManager {
        override fun checkClientTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
        override fun checkServerTrusted(c: Array<java.security.cert.X509Certificate>?, a: String?) {}
        override fun getAcceptedIssuers() = arrayOf<java.security.cert.X509Certificate>()
    }), null) }
    private fun connect(ctx: SSLContext, sniHost: String?, verifyAs: String? = null, alpn: List<String>? = null): SSLSocket {
        val raw = java.net.Socket("127.0.0.1", mitmSrv.localPort)
        val s = ctx.socketFactory.createSocket(raw, sniHost ?: "127.0.0.1", mitmSrv.localPort, true) as SSLSocket
        s.soTimeout = com.ytfocus.app.Slow.ms(8_000).toInt()
        val prm = s.sslParameters
        if (sniHost != null) prm.serverNames = listOf(SNIHostName(sniHost)) else prm.serverNames = emptyList()
        if (verifyAs != null) prm.endpointIdentificationAlgorithm = "HTTPS"
        if (alpn != null) prm.applicationProtocols = alpn.toTypedArray()
        s.sslParameters = prm
        return s
    }
    private fun getOnce(s: SSLSocket): String {
        s.outputStream.write(get.toByteArray()); s.outputStream.flush()
        val inp = BufferedInputStream(s.inputStream); val head = readHead(inp) ?: return ""
        val len = Regex("(?i)content-length:\\s*(\\d+)").find(head)!!.groupValues[1].toInt(); inp.skip(len.toLong())
        return head.substringBefore("\r\n")
    }
    private fun sanOf(s: SSLSocket) = (s.session.peerCertificates[0] as java.security.cert.X509Certificate).subjectAlternativeNames.map { it[1].toString() }

    @Test fun unusualSniNeverChangesWhichCertificateTheBrowserGets() {
        val snis = listOf("evil.example", "WWW.YOUTUBE.COM", "a".repeat(60) + "." + "b".repeat(60) + "." + "c".repeat(60) + ".example", null)
        for (sni in snis) {
            val t0 = System.currentTimeMillis()
            val s = connect(trustAll, sni); s.startHandshake()
            assertTrue("handshake for SNI '$sni' took ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000))
            assertEquals("cert is for the CONNECT host, not the SNI '$sni'", listOf("www.youtube.com"), sanOf(s))
            assertEquals("still served ('$sni')", "HTTP/1.1 200 OK", getOnce(s)); s.close()
        }
        assertEquals("one forged leaf for all of them (cache keyed by CONNECT host)", 1, certs.forgedCount.get())
        assertTrue("no server-side error: $mitmErrors", mitmErrors.none { it !is java.io.IOException })
    }
    @Test fun aBrowserThatAsksForAnotherHostnameRejectsOurCertificate() {
        val s = connect(trustCa(), "evil.example", verifyAs = "evil.example")
        try { s.startHandshake(); fail("a cert for www.youtube.com must not satisfy evil.example") } catch (e: SSLHandshakeException) { /* expected */ }
        val ok = connect(trustCa(), "www.youtube.com", verifyAs = "www.youtube.com"); ok.startHandshake()
        assertEquals("HTTP/1.1 200 OK", getOnce(ok)); ok.close()
    }
    @Test fun h2OnlyClientIsNeverToldH2AndAnH2PrefaceReachesNobody() {
        val s = connect(trustAll, "www.youtube.com", alpn = listOf("h2"))
        var done = false
        try { s.startHandshake(); done = true } catch (e: javax.net.ssl.SSLException) { println("h2-only client: handshake refused: ${e.javaClass.simpleName}") }
        if (done) {
            println("h2-only client: negotiated protocol='${s.applicationProtocol}'")
            assertNotEquals("we speak HTTP/1.1 only and must never select h2", "h2", s.applicationProtocol)
            val t0 = System.currentTimeMillis()
            try { s.outputStream.write("PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".toByteArray()); s.outputStream.flush(); s.inputStream.read() } catch (_: Exception) {}
            assertTrue("answered or closed in bounded time", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000))
            assertEquals("an HTTP/2 preface must not be forwarded to the origin as a request", 0, hits.get())
        }
        s.close()
    }
    @Test fun clientThatStallsMidHandshakeReleasesTheThread() {
        val raw = java.net.Socket("127.0.0.1", mitmSrv.localPort)
        raw.getOutputStream().write(byteArrayOf(0x16, 0x03, 0x01, 0x00, 0xf0.toByte(), 0x01, 0x00, 0x00)); raw.getOutputStream().flush()
        val t0 = System.currentTimeMillis()
        while (active.get() > 0 || System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(200)) { if (System.currentTimeMillis() - t0 > com.ytfocus.app.Slow.ms(6000)) break; Thread.sleep(25) }
        println("stalled handshake: server thread released after ${System.currentTimeMillis() - t0} ms, errors ${mitmErrors.map { it.javaClass.simpleName }}")
        assertEquals("MITM thread must give up on a silent browser (handshake timeout ${handshakeMs} ms)", 0, active.get())
        raw.close()
    }
    @Test fun clientThatConnectsAndSendsNothingReleasesTheThread() {
        val raw = java.net.Socket("127.0.0.1", mitmSrv.localPort)
        val t0 = System.currentTimeMillis(); Thread.sleep(com.ytfocus.app.Slow.ms(100))
        while (active.get() > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(6000)) Thread.sleep(25)
        assertEquals(0, active.get()); raw.close()
    }
    private fun fds() = java.io.File("/proc/self/fd").list()?.size ?: -1

    @Test fun fourteenConcurrentConnectionsShareOneForgedCertAndLeakNothing() {
        // warm up lazy statics so the baseline is fair
        connect(trustAll, "www.youtube.com").also { it.startHandshake(); getOnce(it); it.close() }
        /* settle: wait for the warm-up connection's thread to leave, then a scaled beat for the sockets to close */
        com.ytfocus.app.Eventually.waitUntil { active.get() == 0 }
        Thread.sleep(com.ytfocus.app.Slow.ms(300))
        val fd0 = fds(); val th0 = com.ytfocus.app.StableBaseline.threads(); val forged0 = certs.forgedCount.get()
        val ok = AtomicInteger(); val errs = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val ths = List(14) { thread { try { val s = connect(trustAll, "www.youtube.com"); s.startHandshake(); repeat(3) { if (getOnce(s) == "HTTP/1.1 200 OK") ok.incrementAndGet() }; s.close() } catch (e: Throwable) { errs.add(e) } } }
        ths.forEach { it.join(30_000) }
        assertTrue("errors: $errs", errs.isEmpty()); assertEquals(14 * 3, ok.get())
        assertEquals("a cached host is never forged again", forged0, certs.forgedCount.get())
        poolRef!!.clear()   /* idle origin sockets are pooled by design (max 8 per host); they are not a leak */
        val t0 = System.currentTimeMillis()
        while ((active.get() > 0 || fds() > fd0 + 2 || Thread.activeCount() > th0 + 3) && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(8000)) Thread.sleep(50)
        println("14x3: fds $fd0 -> ${fds()}, threads $th0 -> ${Thread.activeCount()}, active ${active.get()}, forged ${certs.forgedCount.get()}")
        assertEquals("all MITM sessions ended", 0, active.get())
        assertTrue("fd leak: $fd0 -> ${fds()}", fds() <= fd0 + 2)
        assertTrue("thread leak: $th0 -> ${Thread.activeCount()}", Thread.activeCount() <= th0 + 3)
    }
    @Test fun fourteenConcurrentHandshakesAcrossThreeHostsForgeExactlyThree() {
        hostOf = { "h${nextHost.getAndIncrement() % 3}.youtube.com" }
        val errs = java.util.Collections.synchronizedList(mutableListOf<Throwable>())
        val ths = List(14) { thread { try { val s = connect(trustAll, "x.youtube.com"); s.startHandshake(); s.close() } catch (e: Throwable) { errs.add(e) } } }
        ths.forEach { it.join(30_000) }
        assertTrue("errors: $errs", errs.isEmpty())
        assertEquals("3 distinct hosts -> 3 certs even under a stampede", 3, certs.forgedCount.get())
        val t0 = System.currentTimeMillis(); while (active.get() > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(5000)) Thread.sleep(25)
        assertEquals(0, active.get())
    }

    // ---------- TcpBridge -> proxy CONNECT ----------
    private fun fakeProxy(behave: (java.net.Socket) -> Unit): ServerSocket {
        val ss = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { try { while (true) { val c = ss.accept(); thread(isDaemon = true) { try { behave(c) } catch (_: Exception) {} } } } catch (_: Exception) {} }
        return ss
    }
    @Test fun proxyThatNeverRepliesToConnectIsGivenUpOn() {
        val ss = fakeProxy { c -> Thread.sleep(30_000); c.close() }
        val t0 = System.currentTimeMillis()
        val r = com.ytfocus.app.vpn.TcpUtil.proxyConnect(java.net.Socket(), ss.localPort, "www.youtube.com", 443, replyMs = 500)
        assertNull(r); assertTrue("bounded: ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(10_000)); ss.close()
    }
    @Test fun proxyReplyIsReturnedAndSocketLeftWithoutTimeout() {
        val ss = fakeProxy { c -> c.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray()); Thread.sleep(2000) }
        val s = java.net.Socket()
        assertEquals("HTTP/1.1 200 Connection Established", com.ytfocus.app.vpn.TcpUtil.proxyConnect(s, ss.localPort, "www.youtube.com", 443, replyMs = 2000))
        assertEquals("no read timeout once the tunnel is up (long-lived streams)", 0, s.soTimeout); s.close(); ss.close()
    }
    @Test fun proxyThatClosesOrBabblesGivesNull() {
        val a = fakeProxy { c -> c.close() }
        assertNull(com.ytfocus.app.vpn.TcpUtil.proxyConnect(java.net.Socket(), a.localPort, "www.youtube.com", 443, replyMs = 1000)); a.close()
        val b = fakeProxy { c -> c.getOutputStream().write(ByteArray(20000) { 'x'.code.toByte() }); Thread.sleep(1000) }
        assertNull(com.ytfocus.app.vpn.TcpUtil.proxyConnect(java.net.Socket(), b.localPort, "www.youtube.com", 443, replyMs = 1000)); b.close()
    }
    @Test fun deadProxyPortFailsFastWithAnException() {
        val port = ServerSocket(0).use { it.localPort }
        try { com.ytfocus.app.vpn.TcpUtil.proxyConnect(java.net.Socket(), port, "www.youtube.com", 443); fail("should throw") } catch (_: java.io.IOException) {}
    }
}
