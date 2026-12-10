package com.ytfocus.app.proxy

import com.ytfocus.app.ui.SetupFlow
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.math.BigInteger

/* When the app replaces a CA that was already on disk (older version without name constraints, expired, damaged), the copy the
   user installed no longer matches. Setup must reopen at the CA step; a first run or a kept CA must not touch the flag. */
class CaReplacedSetupTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytfrep", "").let { it.delete(); it.mkdirs(); it }
    private fun src(vararg c: String) = c.map(::File).first { it.exists() }.readText().filterNot { it.isWhitespace() }
    private val day = 24L * 3600 * 1000

    @Test fun doneStaysDoneWhenNothingWasReplaced() = assertTrue(setupDoneAfterCaLoad(done = true, replacedExisting = false))
    @Test fun doneIsClearedWhenAnExistingCaWasReplaced() = assertFalse(setupDoneAfterCaLoad(done = true, replacedExisting = true))
    @Test fun notDoneStaysNotDone() {
        assertFalse(setupDoneAfterCaLoad(done = false, replacedExisting = false))
        assertFalse(setupDoneAfterCaLoad(done = false, replacedExisting = true))
    }

    @Test fun firstRunIsNotAReplacement() = assertFalse(loadOrGenerateCaReport(tmp()).replacedExisting)
    @Test fun aKeptCaIsNotAReplacement() {
        val d = tmp()
        loadOrGenerateCa(d)
        val r = loadOrGenerateCaReport(d)
        assertFalse(r.replacedExisting)
    }
    @Test fun aLegacyCaWithoutNameConstraintsIsAReplacement() {
        val d = tmp()
        /* same files an older version wrote: valid, but no name constraints */
        val serial = CaUpgradeLegacy.write(d)
        val r = loadOrGenerateCaReport(d)
        assertTrue(r.replacedExisting)
        assertNotEquals(serial, r.material.cert.serialNumber)
    }
    @Test fun anExpiredCaIsAReplacement() {
        val d = tmp()
        generateCa(d, File(d, "key.der"), File(d, "cert.der"), System.currentTimeMillis() - 800 * day)
        assertTrue(loadOrGenerateCaReport(d).replacedExisting)
    }
    @Test fun aDamagedKeyIsAReplacement() {
        val d = tmp()
        loadOrGenerateCa(d)
        File(d, "key.der").writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(loadOrGenerateCaReport(d).replacedExisting)
    }
    @Test fun aKeyWithoutItsCertIsAReplacement() {
        val d = tmp()
        loadOrGenerateCa(d)
        File(d, "cert.der").delete()
        assertTrue(loadOrGenerateCaReport(d).replacedExisting)
    }

    /** The service can be the first to load the CA after an update, so the flag is written where the CA is loaded, not in a screen. */
    @Test fun loadingTheCaForTheAppReopensSetupWhenItWasReplaced() {
        val s = src("src/main/java/com/ytfocus/app/proxy/Certs.kt", "app/src/main/java/com/ytfocus/app/proxy/Certs.kt")
        assertTrue(s.contains("loadOrGenerateCaReport(dir)"))
        assertTrue(s.contains("if(load.replacedExisting)reopenSetup(ctx.applicationContext)"))
        assertTrue(s.contains("getSharedPreferences(\"ytf_setup\",Context.MODE_PRIVATE)"))
        assertTrue(s.contains("putBoolean(\"done\",setupDoneAfterCaLoad("))
    }
    /** Pin: the names the proxy package writes are the ones the Setup screen reads. */
    @Test fun setupScreenReadsTheSameFlag() {
        val s = src("src/main/java/com/ytfocus/app/ui/SetupScreen.kt", "app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt")
        assertTrue(s.contains("privateconstvalPREFS=\"ytf_setup\""))
        assertTrue(s.contains("privateconstvalDONE=\"done\""))
        assertTrue(s.contains("SafePrefs.bool(p,DONE,false)"))
    }
    /** Pin: with notifications allowed and the service already running after the update, the wizard lands on the CA step. */
    @Test fun wizardOpensAtTheCertificateStepAfterAReplacement() {
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(notif = true, cert = false, running = true, battery = true, skippedBattery = false))
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(notif = true, cert = false, running = false, battery = true, skippedBattery = false))
    }
}

internal object CaUpgradeLegacy {
    /** A CA the way a version without name constraints wrote it (same CN prefix, same file names). Returns its serial. */
    fun write(d: File): BigInteger {
        val kp = java.security.KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val name = org.bouncycastle.asn1.x500.X500Name("CN=YTFocus CA 0badc0de")
        val now = System.currentTimeMillis()
        val serial = BigInteger.valueOf(now)
        val cert = org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder(name, serial, java.util.Date(now - 86_400_000L), java.util.Date(now + 365L * 86_400_000L), name, kp.public).apply {
            addExtension(org.bouncycastle.asn1.x509.Extension.basicConstraints, true, org.bouncycastle.asn1.x509.BasicConstraints(true))
            addExtension(org.bouncycastle.asn1.x509.Extension.keyUsage, true, org.bouncycastle.asn1.x509.KeyUsage(org.bouncycastle.asn1.x509.KeyUsage.keyCertSign or org.bouncycastle.asn1.x509.KeyUsage.cRLSign))
        }.build(org.bouncycastle.operator.jcajce.JcaContentSignerBuilder("SHA256withRSA").build(kp.private)).let { org.bouncycastle.cert.jcajce.JcaX509CertificateConverter().getCertificate(it) }
        File(d, "key.der").writeBytes(kp.private.encoded)
        File(d, "cert.der").writeBytes(cert.encoded)
        return serial
    }
}
