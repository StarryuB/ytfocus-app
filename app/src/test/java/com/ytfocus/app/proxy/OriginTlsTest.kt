package com.ytfocus.app.proxy

import org.bouncycastle.asn1.x509.*
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.*
import org.junit.Test
import java.math.BigInteger
import java.net.InetAddress
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Date
import javax.net.ssl.*
import kotlin.concurrent.thread

class OriginTlsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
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
        val server = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
        val ts = KeyStore.getInstance("PKCS12").apply { load(null, null); setCertificateEntry("c", cert) }
        val tmf = TrustManagerFactory.getInstance("PKIX").apply { init(ts) }
        val client = SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }
        return server to client
    }

    /* true if the client handshake for SNI/host "www.youtube.com" succeeded */
    private fun handshake(certSan: String, harden: Boolean): Boolean {
        val (sctx, cctx) = ctxFor(certSan)
        val srv = sctx.serverSocketFactory.createServerSocket(0, 5, InetAddress.getByName("127.0.0.1")) as SSLServerSocket
        val t = thread { try { (srv.accept() as SSLSocket).apply { startHandshake(); close() } } catch (_: Exception) {} }
        try {
            val plain = Socket("127.0.0.1", srv.localPort)
            plain.soTimeout = 5000
            val s = cctx.socketFactory.createSocket(plain, "www.youtube.com", srv.localPort, true) as SSLSocket
            val p = s.sslParameters
            if (harden) OriginPool.hardenParams(p)
            s.sslParameters = p
            return try { s.startHandshake(); true } catch (e: SSLException) { false } finally { s.close() }
        } finally { srv.close(); t.join(2000) }
    }

    @Test fun withoutHardeningWrongHostCertIsAccepted() { assertTrue(handshake("evil.example", false)) }
    @Test fun hardeningRejectsWrongHostCert() { assertFalse(handshake("evil.example", true)) }
    @Test fun hardeningAcceptsMatchingCert() { assertTrue(handshake("www.youtube.com", true)) }
}
