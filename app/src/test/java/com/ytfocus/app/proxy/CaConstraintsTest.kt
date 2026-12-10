package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.SecureRandom

class CaConstraintsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ca(): CaMaterial {
        val d = File.createTempFile("ytfca", "").let { it.delete(); it.mkdirs(); it }
        return generateCa(d, File(d, "k"), File(d, "c"))
    }

    /* The JDK path validator does not support name constraints in a trust anchor, so
       apply the CA's extension with BouncyCastle's checker (the same rule OpenSSL and
       Chrome enforce; the OpenSSL result is recorded in STATUS.md). */
    private fun validates(m: CaMaterial, host: String): Boolean {
        val (_, leaf) = forgeLeaf(m.cert, m.key, host, SecureRandom())
        leaf.verify(m.cert.publicKey)
        val ext = org.bouncycastle.asn1.ASN1OctetString.getInstance(m.cert.getExtensionValue("2.5.29.30")).octets
        val nc = org.bouncycastle.asn1.x509.NameConstraints.getInstance(ext)
        val v = org.bouncycastle.jce.provider.PKIXNameConstraintValidator()
        v.intersectPermittedSubtree(nc.permittedSubtrees)
        return try {
            v.checkPermitted(org.bouncycastle.asn1.x509.GeneralName(org.bouncycastle.asn1.x509.GeneralName.dNSName, host))
            true
        } catch (e: Exception) { false }
    }

    @Test fun caCarriesCriticalNameConstraints() {
        assertTrue(hasNameConstraints(ca().cert))
    }

    @Test fun leafForYoutubeValidates() {
        val m = ca()
        assertTrue(validates(m, "m.youtube.com"))
        assertTrue(validates(m, "www.youtube.com"))
    }

    @Test fun leafForOtherDomainsIsRejected() {
        val m = ca()
        for (h in listOf("example.com", "bank.example.org", "notyoutube.com", "youtube.com.evil.net"))
            assertFalse("should reject $h", validates(m, h))
    }
}
