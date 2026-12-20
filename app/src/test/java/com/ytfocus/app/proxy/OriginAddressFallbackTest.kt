package com.ytfocus.app.proxy

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.*

/**
 * A host name with more than one address (the normal case for youtube.com): the relay must try the next address when
 * the first one does not accept the connection. Today BoundedDns.resolve returns a[0] and a dead first record fails
 * the page until the resolver happens to change its order (docs/KNOWN_LIMITS.md, "Only the first address of a host is tried").
 */
class OriginAddressFallbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val host = "www.youtube.com"
    private lateinit var srv: SSLServerSocket
    private lateinit var clientCtx: SSLContext
    private val accepted = CopyOnWriteArrayList<SSLSocket>()

    @Before fun up() {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val name = X500Name("CN=$host")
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
        srv = sctx.serverSocketFactory.createServerSocket(0, 20, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        Thread { try { while (true) { val s = srv.accept() as SSLSocket; s.startHandshake(); accepted.add(s) } } catch (_: Exception) {} }
            .apply { isDaemon = true }.start()
    }

    @After fun down() { ProxyTestPools.closeAll(); try { srv.close() } catch (_: Exception) {}; accepted.forEach { try { it.close() } catch (_: Exception) {} } }

    /* 127.0.0.2 is loopback too, and nothing listens on it: a connect there is refused at once, like a dead A record. */
    private fun dead1() = InetAddress.getByName("127.0.0.2")
    private fun dead2() = InetAddress.getByName("127.0.0.3")
    private fun live() = InetAddress.getByName("127.0.0.1")

    private fun pool(dns: (String) -> Array<InetAddress>) = TrackedPool(
        protect = {}, route = null, sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 5000, dns = dns)

    @Test fun theSecondAddressIsTriedWhenTheFirstRefuses() {
        val p = pool { _ -> arrayOf(dead1(), live()) }
        val s = p.connect(host, srv.localPort)
        assertFalse("a connection to the second address", s.isClosed)
        assertEquals("one TLS handshake at the live address", 1, accepted.size)
    }

    @Test fun theThirdAddressIsTriedWhenTwoRefuse() {
        val p = pool { _ -> arrayOf(dead1(), dead2(), live()) }
        val s = p.connect(host, srv.localPort)
        assertFalse(s.isClosed)
    }

    @Test fun everyAddressRefusingIsOneIOExceptionThatNamesTheHost() {
        val p = pool { _ -> arrayOf(dead1(), dead2()) }
        try {
            p.connect(host, srv.localPort)
            fail("connect must fail when no address accepts")
        } catch (e: java.io.IOException) {
            assertTrue("the message names the host: ${e.message}", (e.message ?: "").contains(host))
        }
    }

    @Test fun atMostThreeAddressesAreTried() {
        /* five dead records must not cost five connect budgets: the message counts the attempts, not the addresses */
        val p = pool { _ -> arrayOf(dead1(), dead2(), InetAddress.getByName("127.0.0.4"), InetAddress.getByName("127.0.0.5"), InetAddress.getByName("127.0.0.6")) }
        try {
            p.connect(host, srv.localPort)
            fail("connect must fail when no address accepts")
        } catch (e: java.io.IOException) {
            assertTrue("three tries, not five: ${e.message}", (e.message ?: "").contains("3 address(es)"))
        }
    }

    @Test fun oneAddressStillConnectsOnItsOwn() {
        val p = pool { _ -> arrayOf(live()) }
        val s = p.connect(host, srv.localPort)
        assertFalse(s.isClosed)
    }

    @Test fun theRouteOverrideStillWinsOverDns() {
        /* a test or an override that pins one address must not be multiplied by the fallback */
        var asked = 0
        val p = TrackedPool(protect = {}, route = { _, _ -> java.net.InetSocketAddress(live(), srv.localPort) },
            sslFactory = { clientCtx.socketFactory }, readTimeoutMs = 5000,
            dns = { _ -> asked++; arrayOf(dead1(), live()) })
        val s = p.connect(host, srv.localPort)
        assertFalse(s.isClosed)
        assertEquals("dns is not consulted when a route is pinned", 0, asked)
    }
}
