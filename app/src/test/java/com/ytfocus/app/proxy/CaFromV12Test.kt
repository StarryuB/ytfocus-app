package com.ytfocus.app.proxy

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralSubtree
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.cert.X509Certificate

/* Upgrade over an install that already holds a CA written by an older version (1.2 shape: CA flag and key usage, no name constraints).
   Expected: the old pair is replaced by a working, name-constrained CA, the caller is told (setup reopens at the CA step), a second start keeps the new one, and nothing crashes.
   Synthetic: the old files are rebuilt here, not copied from a real 1.2 install. Written without a run. */
class CaFromV12Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytfv12", "").let { it.delete(); it.mkdirs(); it }
    private val day = 24L * 3600 * 1000

    /** An old-shaped CA written to key.der and cert.der exactly like generateCa does (PKCS8 key, DER cert). */
    private fun writeOldCa(dir: File, cn: String = "CN=YTFocus CA 0a1b2c3d", constraints: Boolean = false, startMs: Long = System.currentTimeMillis() - 30 * day): X509Certificate {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val name = X500Name(cn)
        val b = JcaX509v3CertificateBuilder(name, BigInteger(64, SecureRandom()), java.util.Date(startMs), java.util.Date(startMs + 3650 * day), name, kp.public)
        b.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
        b.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
        if (constraints) b.addExtension(Extension.nameConstraints, true,
            NameConstraints(arrayOf(GeneralSubtree(GeneralName(GeneralName.dNSName, CA_PERMITTED_DNS))), null))
        val cert = JcaX509CertificateConverter().getCertificate(b.build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)))
        File(dir, "key.der").writeBytes(kp.private.encoded)
        File(dir, "cert.der").writeBytes(cert.encoded)
        return cert
    }

    @Test fun theOldCaIsReallyOldShaped() {
        val old = writeOldCa(tmp())
        assertFalse(hasNameConstraints(old))
        old.checkValidity()
    }

    @Test fun v12CaWithoutNameConstraintsIsReplacedAndReported() {
        val d = tmp(); val old = writeOldCa(d)
        val r = loadOrGenerateCaReport(d)
        assertTrue("the user's installed copy is stale: must be reported", r.replacedExisting)
        assertNotEquals(old.serialNumber, r.material.cert.serialNumber)
        assertTrue(hasNameConstraints(r.material.cert))
        assertTrue(keyMatchesCert(r.material.key, r.material.cert))
        r.material.cert.checkValidity()
        assertArrayEquals("the files on disk are the new pair", r.material.cert.encoded, File(d, "cert.der").readBytes())
        assertArrayEquals(r.material.key.encoded, File(d, "key.der").readBytes())
    }

    @Test fun replacingReopensSetupAtTheCaStepButAFirstRunDoesNot() {
        assertFalse(setupDoneAfterCaLoad(done = true, replacedExisting = true))
        assertTrue(setupDoneAfterCaLoad(done = true, replacedExisting = false))
        assertFalse(setupDoneAfterCaLoad(done = false, replacedExisting = false))
        assertFalse("nothing on disk: a first run is not a replacement", loadOrGenerateCaReport(tmp()).replacedExisting)
    }

    @Test fun theNewCaIsKeptOnTheNextStart() {
        val d = tmp(); writeOldCa(d)
        val first = loadOrGenerateCaReport(d)
        val second = loadOrGenerateCaReport(d)
        assertFalse(second.replacedExisting)
        assertEquals(first.material.cert.serialNumber, second.material.cert.serialNumber)
    }

    @Test fun aCurrentCaIsNotTouched() {
        val d = tmp(); val m = generateCa(d, File(d, "key.der"), File(d, "cert.der"))
        val r = loadOrGenerateCaReport(d)
        assertFalse(r.replacedExisting)
        assertEquals(m.cert.serialNumber, r.material.cert.serialNumber)
    }

    @Test fun anOldNameWithConstraintsIsStillReplaced() {
        val d = tmp(); val old = writeOldCa(d, cn = "CN=YTFocus Local CA", constraints = true)
        assertTrue(hasNameConstraints(old))
        val r = loadOrGenerateCaReport(d)
        assertTrue(r.replacedExisting)
        assertTrue(r.material.cert.subjectX500Principal.name.startsWith("CN=YTFocus CA "))
    }

    @Test fun leavesFromTheNewCaVerifyAgainstTheNewCaOnly() {
        val d = tmp(); val old = writeOldCa(d)
        val m = loadOrGenerateCaReport(d).material
        val (_, leaf) = forgeLeaf(m.cert, m.key, "www.youtube.com", SecureRandom())
        leaf.verify(m.cert.publicKey)
        assertTrue("a leaf must not verify against the replaced CA", runCatching { leaf.verify(old.publicKey) }.isFailure)
        assertNotNull(Certs(m).serverContext("m.youtube.com"))
    }

    @Test fun leftoverTempFilesFromATornWriteDoNotStopTheUpgrade() {
        val d = tmp(); writeOldCa(d)
        File(d, "key.tmp").writeBytes(ByteArray(10) { 1 }); File(d, "cert.tmp").writeBytes(ByteArray(10) { 2 })
        val r = loadOrGenerateCaReport(d)
        assertTrue(r.replacedExisting)
        assertTrue(keyMatchesCert(r.material.key, r.material.cert))
        assertFalse(File(d, "key.tmp").exists()); assertFalse(File(d, "cert.tmp").exists())
    }

    @Test fun onlyTheOldCertLeftBehindIsReplacedAndReported() {
        val d = tmp(); writeOldCa(d); File(d, "key.der").delete()
        val r = loadOrGenerateCaReport(d)
        assertTrue(r.replacedExisting)
        assertTrue(File(d, "key.der").isFile && File(d, "cert.der").isFile)
        assertTrue(keyMatchesCert(r.material.key, r.material.cert))
    }
}
