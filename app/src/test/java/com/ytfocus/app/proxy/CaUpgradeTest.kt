package com.ytfocus.app.proxy

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.util.Date

/* The CA across an app update: the files of the previous version are loaded, kept, or replaced on purpose. */
class CaUpgradeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytfupg", "").let { it.delete(); it.mkdirs(); it }

    /** A CA the way a version without name constraints wrote it (same CN prefix, same file names). */
    private fun writeLegacyCa(d: File): BigInteger {
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val name = X500Name("CN=YTFocus CA 0badc0de")
        val now = System.currentTimeMillis()
        val serial = BigInteger.valueOf(now)
        val cert = JcaX509v3CertificateBuilder(name, serial, Date(now - 86_400_000L), Date(now + 365L * 86_400_000L), name, kp.public).apply {
            addExtension(Extension.basicConstraints, true, BasicConstraints(true))
            addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
        }.build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { JcaX509CertificateConverter().getCertificate(it) }
        File(d, "key.der").writeBytes(kp.private.encoded)
        File(d, "cert.der").writeBytes(cert.encoded)
        return serial
    }

    /** Pin: the hardening in 2.x (name constraints) is applied on update by replacing the old unconstrained CA. */
    @Test fun aCaWithoutNameConstraintsFromAnOlderVersionIsReplaced() {
        val d = tmp()
        val oldSerial = writeLegacyCa(d)
        val m = loadOrGenerateCa(d)
        assertNotEquals(oldSerial, m.cert.serialNumber)
        assertTrue(hasNameConstraints(m.cert))
        assertArrayEquals("the new CA is what is on disk now", m.cert.encoded, File(d, "cert.der").readBytes())
    }
    /** Pin: a CA this version wrote is the same CA after every restart or update, so the copy the user installed keeps matching. */
    @Test fun aCurrentCaIsKeptByteForByteAcrossReloads() {
        val d = tmp()
        val a = loadOrGenerateCa(d)
        val b = loadOrGenerateCa(d)
        val c = loadOrGenerateCa(d)
        assertArrayEquals(a.cert.encoded, b.cert.encoded)
        assertArrayEquals(a.cert.encoded, c.cert.encoded)
        assertArrayEquals(a.key.encoded, c.key.encoded)
    }
    /** Pin: leftovers of an interrupted generate do not stop the next start. */
    @Test fun leftoverTempFilesFromAnInterruptedWriteAreHarmless() {
        val d = tmp()
        File(d, "key.tmp").writeBytes(byteArrayOf(1, 2, 3))
        File(d, "cert.tmp").writeBytes(byteArrayOf(4, 5, 6))
        val m = loadOrGenerateCa(d)
        assertTrue(hasNameConstraints(m.cert))
        assertArrayEquals(m.cert.encoded, loadOrGenerateCa(d).cert.encoded)
    }
    /** A CA that could not be saved must not be handed out as if it were: after a restart the app would make another one and the copy the user installed would never match. */
    @Test fun aCaThatCannotBeSavedFailsInsteadOfBeingUsedUnsaved() {
        val d = tmp()
        val keyFile = File(d, "key.der")
        keyFile.mkdirs(); File(keyFile, "blocker").writeText("x")   /* a rename onto a non-empty directory fails */
        val r = runCatching { generateCa(d, keyFile, File(d, "cert.der")) }
        assertTrue("generateCa returned a CA that is not on disk", r.isFailure)
        assertFalse("no half-written cert left behind", File(d, "cert.der").exists())
    }
}
