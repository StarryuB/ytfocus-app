package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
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
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.*
import kotlin.concurrent.thread

/* lane/origin-tls-oracle. App -> origin TLS through the real OriginPool.connect / Http1.relay, against a local TLS server with a wrong-host, expired, not-yet-valid or untrusted certificate.
   Oracle: RFC 6125 6.4 (reference identity = the host asked for, SAN dNSName, wildcard only as the whole left-most label and matching exactly one label, case-insensitive) and
   RFC 6066 3 (SNI is the host name without trailing dot). The client trusts the test certificate (so only the rule under test can fail) except where "untrusted" is the point.
   Seed fixed, cases from FuzzSize (capped: one TLS handshake per case). NOT COMPILED, NOT RUN. */
class OriginTlsOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = minOf(com.ytfocus.app.FuzzSize.cases(), 300)
    private val keyPair by lazy { KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair() }

    private val caKeyPair by lazy { KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair() }

    private class Srv(val port: Int, val server: ServerSocket, val snis: CopyOnWriteArrayList<String>, val appBytes: AtomicInteger, val handshakes: AtomicInteger) { fun close() { try { server.close() } catch (_: Exception) {} } }

    /** cert for [san] valid from now+[startMs] for [lifeMs]; returns (server context, client context that trusts exactly that cert). */
    private fun ctx(san: String, startMs: Long = -60_000, lifeMs: Long = 3_600_000): Pair<SSLContext, SSLContext> {
        val kp = keyPair
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$san")
        val now = System.currentTimeMillis()
        /* JSSE does not check the dates of a directly trusted cert, so the leaf is signed by a CA (valid +-2 days) and only the CA is trusted */
        val caName = org.bouncycastle.asn1.x500.X500Name("CN=oracle test CA")
        val ca = JcaX509v3CertificateBuilder(caName, BigInteger.valueOf(now + 1), Date(now - 172_800_000L), Date(now + 172_800_000L), caName, caKeyPair.public)
            .addExtension(Extension.basicConstraints, true, BasicConstraints(true))
            .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(caKeyPair.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val cert = JcaX509v3CertificateBuilder(caName, BigInteger.valueOf(now), Date(now + startMs), Date(now + startMs + lifeMs), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, san)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(caKeyPair.private))
            .let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val srv = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", ca) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        val cli = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        return srv to cli
    }

    private fun serve(sctx: SSLContext): Srv {
        val ss = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
        val snis = CopyOnWriteArrayList<String>(); val app = AtomicInteger(); val hs = AtomicInteger()
        thread(isDaemon = true) {
            while (true) {
                val raw = try { ss.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) {
                    try {
                        val s = sctx.socketFactory.createSocket(raw, null, raw.port, true) as SSLSocket
                        s.useClientMode = false; s.soTimeout = 3000
                        s.startHandshake(); hs.incrementAndGet()
                        (s.session as? ExtendedSSLSession)?.requestedServerNames?.forEach { snis.add(SNIHostName(it.encoded).asciiName) }
                        s.soTimeout = 500
                        val inp = BufferedInputStream(s.inputStream)
                        val b = try { inp.read() } catch (_: Exception) { -1 }
                        if (b >= 0) {
                            app.incrementAndGet()
                            while (true) { val c = try { inp.read() } catch (_: Exception) { -1 }; if (c < 0) break; if (inp.available() == 0) break }
                            s.outputStream.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray()); s.outputStream.flush()
                        }
                        s.close()
                    } catch (_: Exception) { try { raw.close() } catch (_: Exception) {} }
                }
            }
        }
        return Srv(ss.localPort, ss, snis, app, hs)
    }

    private class Plain { val made = CopyOnWriteArrayList<Socket>(); fun make(): Socket = Socket().also { made.add(it) } }
    private fun pool(port: Int, cli: SSLContext?, plain: Plain = Plain(), dns: ((String) -> Array<InetAddress>)? = null): OriginPool =
        if (dns == null) OriginPool(protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", port) }, sslFactory = { cli?.socketFactory ?: SSLSocketFactory.getDefault() as SSLSocketFactory }, readTimeoutMs = 3000, newSocket = { plain.make() })
        else OriginPool(protect = {}, route = null, sslFactory = { cli?.socketFactory ?: SSLSocketFactory.getDefault() as SSLSocketFactory }, readTimeoutMs = 3000, newSocket = { plain.make() }, dns = dns)

    private fun matches(san: String, host: String): Boolean {
        val s = san.lowercase(); val h = host.lowercase().trimEnd('.')
        if (s.startsWith("*.")) { val i = h.indexOf('.'); return i > 0 && h.substring(i + 1) == s.drop(2) }
        return s == h
    }
    private fun tryConnect(p: OriginPool, host: String, port: Int): Throwable? = try { p.connect(host, port).close(); null } catch (e: Throwable) { e }

    /* ---- pins: current behaviour is right, PASS on RED ---- */

    @Test fun sniIsTheHostAskedFor() {
        val (s, c) = ctx("www.youtube.com"); val srv = serve(s)
        try {
            assertNull(tryConnect(pool(srv.port, c), "www.youtube.com", srv.port))
            com.ytfocus.app.Eventually.waitUntil(5_000) { srv.snis.isNotEmpty() }
            assertEquals(listOf("www.youtube.com"), srv.snis.toList())
        } finally { srv.close() }
    }

    @Test fun seededHostnameVerificationAgainstRfc6125() {
        val r = Random(seed)
        val sans = listOf("www.youtube.com", "*.youtube.com", "m.youtube.com", "youtube.com", "evil.example", "*.googlevideo.com", "www.youtube.com.evil.net", "*.m.youtube.com", "WWW.YouTube.com")
        val hosts = listOf("www.youtube.com", "m.youtube.com", "youtube.com", "a.b.youtube.com", "WWW.YOUTUBE.COM", "music.youtube.com", "rr1.googlevideo.com", "evil.example", "x.m.youtube.com")
        val made = HashMap<String, Pair<SSLContext, SSLContext>>()
        var yes = 0; var no = 0
        repeat(cases) { i ->
            val san = sans[r.nextInt(sans.size)]; val host = hosts[r.nextInt(hosts.size)]
            val (s, c) = made.getOrPut(san) { ctx(san) }
            val srv = serve(s)
            try {
                val e = tryConnect(pool(srv.port, c), host, srv.port)
                val want = matches(san, host)
                assertEquals("case $i cert for [$san], host [$host]: handshake ${if (want) "must succeed, got $e" else "must be refused"}", want, e == null)
                if (want) yes++ else no++
            } finally { srv.close() }
        }
        assertTrue("both outcomes reached (yes=$yes no=$no)", yes > cases / 20 && no > cases / 20)
    }

    @Test fun badCertificatesAreRefusedClosedAndNothingIsSent() {
        data class Bad(val what: String, val san: String, val start: Long, val life: Long, val trust: Boolean)
        for (b in listOf(Bad("wrong host", "evil.example", -60_000, 3_600_000, true), Bad("expired", "www.youtube.com", -7_200_000, 3_600_000, true),
            Bad("not yet valid", "www.youtube.com", 3_600_000, 3_600_000, true), Bad("self-signed, not trusted", "www.youtube.com", -60_000, 3_600_000, false))) {
            val (s, c) = ctx(b.san, b.start, b.life); val srv = serve(s); val plain = Plain()
            try {
                val p = pool(srv.port, if (b.trust) c else null, plain)
                val e = tryConnect(p, "www.youtube.com", srv.port)
                assertTrue("${b.what}: must fail with a TLS error, got $e", e is SSLException)
                assertTrue("${b.what}: the TCP socket is closed", plain.made.isNotEmpty() && plain.made.all { it.isClosed })
                assertEquals("${b.what}: nothing pooled", 0, p.idleCount())
                val bw = try { p.borrow("www.youtube.com", srv.port); null } catch (x: Throwable) { x }
                assertTrue("${b.what}: borrow throws too", bw is SSLException)
                Thread.sleep(com.ytfocus.app.Slow.ms(300))
                assertEquals("${b.what}: no application byte reached the server", 0, srv.appBytes.get())
                assertEquals("${b.what}: no handshake completed", 0, srv.handshakes.get())
            } finally { srv.close() }
        }
    }

    @Test fun aCertificateErrorBecomesA502NeverPlainHttp() {
        val (s, c) = ctx("evil.example"); val srv = serve(s)
        try {
            val out = ByteArrayOutputStream()
            val req = "GET /feed HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n"
            val th = thread { try { Http1.relay(BufferedInputStream(req.toByteArray().inputStream()), out, "www.youtube.com", pool(srv.port, c), HtmlProcessor { h, _, _ -> h }) } catch (_: Throwable) {} }
            th.join(20_000); assertFalse(th.isAlive)
            val text = String(out.toByteArray(), Charsets.ISO_8859_1)
            assertTrue("502, got: ${text.take(40)}", text.startsWith("HTTP/1.1 502"))
            Thread.sleep(com.ytfocus.app.Slow.ms(300))
            assertEquals("the request never reached the origin", 0, srv.appBytes.get())
            assertFalse("no origin content", text.contains("ok"))
        } finally { srv.close() }
    }

    @Test fun oneNameLookupPerConnectAndTheConnectGoesToThatAddress() {
        val (s, c) = ctx("www.youtube.com"); val srv = serve(s)
        try {
            val calls = AtomicInteger(); val asked = CopyOnWriteArrayList<String>()
            val p = pool(srv.port, c, dns = { h -> calls.incrementAndGet(); asked.add(h); arrayOf(InetAddress.getByName("127.0.0.1"), InetAddress.getByName("203.0.113.9")) })
            assertNull(tryConnect(p, "www.youtube.com", srv.port))
            assertEquals("resolved once, so the checked address is the connected address", 1, calls.get())
            assertEquals(listOf("www.youtube.com"), asked.toList())
        } finally { srv.close() }
    }

    /* ---- RED: the gap ---- */

    @Test fun aFullyQualifiedHostWithATrailingDotConnectsWithTheSameIdentity() {
        val (s, c) = ctx("www.youtube.com"); val srv = serve(s)
        try {
            for (h in listOf("www.youtube.com.", "WWW.YouTube.com.")) {
                val e = tryConnect(pool(srv.port, c), h, srv.port)
                assertNull("[$h] must connect (isTarget accepts it, SNI and the reference identity drop the dot), got $e", e)
            }
            com.ytfocus.app.Eventually.waitUntil(5_000) { srv.snis.size >= 2 }
            assertTrue("SNI never carries a dot or capitals: ${srv.snis}", srv.snis.isNotEmpty() && srv.snis.all { it == "www.youtube.com" })
        } finally { srv.close() }
    }
}
