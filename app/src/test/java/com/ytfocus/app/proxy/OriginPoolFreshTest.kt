package com.ytfocus.app.proxy

import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*
import kotlin.concurrent.thread

/* borrow(fresh = true): a retry after a stale pooled socket drops every idle socket of THAT host and opens a new one. */
class OriginPoolFreshTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val hostA = "www.youtube.com"
    private val hostB = "i.ytimg.com"
    private lateinit var srv: SSLServerSocket
    private lateinit var clientCtx: SSLContext
    private val accepted = CopyOnWriteArrayList<SSLSocket>()

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$hostA")
        val t = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(t), Date(t - 60000), Date(t + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(arrayOf(GeneralName(GeneralName.dNSName, hostA), GeneralName(GeneralName.dNSName, hostB))))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val sctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        srv = sctx.serverSocketFactory.createServerSocket(0, 20, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        thread(isDaemon = true) { try { while (true) { val s = srv.accept() as SSLSocket; s.startHandshake(); accepted.add(s) } } catch (_: Exception) {} }
    }
    @After fun down() { ProxyTestPools.closeAll(); srv.close(); accepted.forEach { try { it.close() } catch (_: Exception) {} } }

    private fun pool() = TrackedPool(
        protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", srv.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 5000,
        idleTtlMs = 30_000, recheckAfterMs = 60_000)

    @Test fun freshDropsAllIdleSiblingsOfTheHostAndConnectsNew() {
        val p = pool()
        val s = (1..3).map { p.borrow(hostA, 443).first }
        s.forEach { p.giveBack(hostA, it) }
        val (n, reused) = p.borrow(hostA, 443, fresh = true)
        assertFalse(reused)
        assertTrue("every idle sibling closed", s.all { it.isClosed })
        assertFalse(n.isClosed); assertTrue(s.none { it === n })
        /* nothing idle is left: the next plain borrow connects again instead of reusing a dropped one */
        val (n2, reused2) = p.borrow(hostA, 443)
        assertFalse(reused2); assertNotSame(n, n2)
    }
    @Test fun freshLeavesOtherHostsIdleSocketsAlone() {
        val p = pool()
        val b = p.borrow(hostB, 443).first
        p.giveBack(hostB, b)
        p.borrow(hostA, 443, fresh = true)
        assertFalse(b.isClosed)
        val (b2, reused) = p.borrow(hostB, 443)
        assertTrue(reused); assertSame(b, b2)
    }
    @Test fun freshWithNothingIdleJustConnects() {
        val (s, reused) = pool().borrow(hostA, 443, fresh = true)
        assertFalse(reused); s.outputStream.write(1)
    }
    @Test fun plainBorrowStillReusesAfterAnEarlierFresh() {
        val p = pool()
        val (f, _) = p.borrow(hostA, 443, fresh = true)
        p.giveBack(hostA, f)
        val (r, reused) = p.borrow(hostA, 443)
        assertTrue(reused); assertSame(f, r)
    }
    @Test fun socketReturnedAfterFreshIsReusedAndSiblingCapStillHolds() {
        val p = pool()
        val all = (1..10).map { p.borrow(hostA, 443).first }
        all.forEach { p.giveBack(hostA, it) }
        assertEquals("queue capped at 8, the rest closed", 2, all.count { it.isClosed })
        p.borrow(hostA, 443, fresh = true)
        assertTrue(all.all { it.isClosed })
    }
    @Test fun concurrentFreshBorrowersAllGetOpenSockets() {
        val p = pool()
        (1..4).map { p.borrow(hostA, 443).first }.forEach { p.giveBack(hostA, it) }
        val got = CopyOnWriteArrayList<Pair<SSLSocket, Boolean>>()
        val ts = (1..6).map { i -> thread { got += p.borrow(hostA, 443, fresh = i % 2 == 0) } }
        ts.forEach { it.join(15_000) }
        assertEquals(6, got.size)
        assertEquals("no socket handed out twice", 6, got.map { System.identityHashCode(it.first) }.toSet().size)
        assertTrue(got.none { it.first.isClosed })
    }
}
