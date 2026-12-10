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
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.*
import kotlin.concurrent.thread

/* A pooled origin socket that the server closed silently, or that sat idle too long, must not be handed out again. */
class OriginPoolStaleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val host = "www.youtube.com"
    private lateinit var srv: SSLServerSocket
    private lateinit var clientCtx: SSLContext
    private val accepted = CopyOnWriteArrayList<SSLSocket>()
    private val now = AtomicLong(1_000_000)

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=$host")
        val t = System.currentTimeMillis()
        val cert = JcaX509v3CertificateBuilder(name, BigInteger.valueOf(t), Date(t - 60000), Date(t + 3600000), name, kp.public)
            .addExtension(Extension.subjectAlternativeName, false, GeneralNames(GeneralName(GeneralName.dNSName, host)))
            .build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        val ks = KeyStore.getInstance("PKCS12").apply { load(null, null); setKeyEntry("k", kp.private, charArrayOf(), arrayOf(cert)) }
        val kmf = KeyManagerFactory.getInstance("SunX509").apply { init(ks, charArrayOf()) }
        val sctx = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        clientCtx = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        srv = sctx.serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        thread(isDaemon = true) { try { while (true) { val s = srv.accept() as SSLSocket; s.startHandshake(); accepted.add(s) } } catch (_: Exception) {} }
    }
    @After fun down() { ProxyTestPools.closeAll(); srv.close(); accepted.forEach { try { it.close() } catch (_: Exception) {} } }

    private fun pool() = TrackedPool(
        protect = {}, route = { _, _ -> InetSocketAddress("127.0.0.1", srv.localPort) },
        sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 5000,
        idleTtlMs = 30_000, recheckAfterMs = 0, clock = { now.get() })

    @Test fun healthyIdleSocketIsReused() {
        val p = pool()
        val (s, reused) = p.borrow(host, 443); assertFalse(reused)
        p.giveBack(host, s)
        val (s2, reused2) = p.borrow(host, 443)
        assertTrue(reused2); assertSame(s, s2)
    }

    @Test fun silentlyClosedByServerIsNotReused() {
        val p = pool()
        val (s, _) = p.borrow(host, 443)
        p.giveBack(host, s)
        Thread.sleep(200)
        accepted[0].close() /* server hangs up while the socket sits in the pool */
        Thread.sleep(com.ytfocus.app.Slow.ms(300))
        val (s2, reused2) = p.borrow(host, 443)
        assertFalse("stale socket handed out", reused2); assertNotSame(s, s2)
        s2.outputStream.write(1) /* the fresh one works */
    }

    @Test fun socketIdleBeyondTtlIsNotReused() {
        val p = pool()
        val (s, _) = p.borrow(host, 443)
        p.giveBack(host, s)
        now.addAndGet(31_000)
        val (s2, reused2) = p.borrow(host, 443)
        assertFalse(reused2); assertNotSame(s, s2); assertTrue(s.isClosed)
    }

    /* Network change (Wi-Fi <-> 4G): a socket in use during the change is dead on the old network, but an idle probe cannot see a black hole. It must not go back into the pool. */
    @Test fun socketUsedAcrossANetworkChangeIsNotPooledAgain() {
        val p = pool()
        val (s, _) = p.borrow(host, 443)
        p.clear()                       /* network changed while the request was running */
        p.giveBack(host, s)
        assertTrue("socket from the old network must be closed, not kept", s.isClosed)
        val (s2, reused2) = p.borrow(host, 443)
        assertFalse(reused2); assertNotSame(s, s2)
    }

    @Test fun socketOpenedAfterTheChangeIsPooledNormally() {
        val p = pool()
        p.clear()
        val (s, _) = p.borrow(host, 443)
        p.giveBack(host, s)
        val (s2, reused2) = p.borrow(host, 443)
        assertTrue(reused2); assertSame(s, s2)
    }

    @Test fun eachChangeStalesEarlierSockets() {
        val p = pool()
        val (a, _) = p.borrow(host, 443)
        p.clear(); val (b, _) = p.borrow(host, 443)
        p.clear()
        p.giveBack(host, a); p.giveBack(host, b)
        assertTrue(a.isClosed); assertTrue(b.isClosed)
    }
}
