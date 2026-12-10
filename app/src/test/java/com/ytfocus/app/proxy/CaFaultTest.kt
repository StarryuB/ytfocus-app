package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.SecureRandom
import java.security.Signature

/* Fault paths: the CA on disk is expired, damaged, or its key and cert do not belong together. */
class CaFaultTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytffault", "").let { it.delete(); it.mkdirs(); it }
    private val day = 24L * 3600 * 1000

    private fun pairWorks(m: CaMaterial): Boolean {
        val msg = "x".toByteArray()
        val s = Signature.getInstance("SHA256withRSA").apply { initSign(m.key); update(msg) }.sign()
        return Signature.getInstance("SHA256withRSA").apply { initVerify(m.cert.publicKey); update(msg) }.verify(s)
    }

    @Test fun missingFilesMakeAWorkingCa() {
        val m = loadOrGenerateCa(tmp())
        assertTrue(pairWorks(m))
    }

    @Test fun expiredCaOnDiskIsReplaced() {
        val d = tmp()
        val old = generateCa(d, File(d, "key.der"), File(d, "cert.der"), System.currentTimeMillis() - 800 * day)
        val m = loadOrGenerateCa(d)
        assertNotEquals(old.cert.serialNumber, m.cert.serialNumber)
        m.cert.checkValidity()
    }

    @Test fun damagedKeyFileIsReplaced() {
        val d = tmp()
        val old = generateCa(d, File(d, "key.der"), File(d, "cert.der"))
        File(d, "key.der").writeBytes(ByteArray(20) { 7 })
        val m = loadOrGenerateCa(d)
        assertNotEquals(old.cert.serialNumber, m.cert.serialNumber)
        assertTrue(pairWorks(m))
    }

    @Test fun truncatedCertFileIsReplaced() {
        val d = tmp()
        generateCa(d, File(d, "key.der"), File(d, "cert.der"))
        val c = File(d, "cert.der"); c.writeBytes(c.readBytes().copyOf(40))
        assertTrue(pairWorks(loadOrGenerateCa(d)))
    }

    /* Restoring only one file from a backup gives a key that does not match the cert. The old
       code accepted it, so every forged leaf was signed with the wrong key and TLS failed. */
    @Test fun keyThatDoesNotMatchTheCertIsReplaced() {
        val a = tmp(); val b = tmp()
        generateCa(a, File(a, "key.der"), File(a, "cert.der"))
        generateCa(b, File(b, "key.der"), File(b, "cert.der"))
        File(a, "key.der").writeBytes(File(b, "key.der").readBytes())
        val m = loadOrGenerateCa(a)
        assertTrue("key and cert must match", pairWorks(m))
    }

    /* A leaf from an expired CA would be born expired. Fail loudly instead. */
    @Test fun forgingFromAnExpiredCaFailsFast() {
        val d = tmp()
        val old = generateCa(d, File(d, "k"), File(d, "c"), System.currentTimeMillis() - 800 * day)
        val r = runCatching { forgeLeaf(old.cert, old.key, "www.youtube.com", SecureRandom()) }
        assertTrue("expired CA must not produce a leaf", r.isFailure)
    }

    @Test fun leafNeverOutlivesTheCa() {
        val d = tmp()
        val m = generateCa(d, File(d, "k"), File(d, "c"), System.currentTimeMillis() - 700 * day)
        val (_, leaf) = forgeLeaf(m.cert, m.key, "www.youtube.com", SecureRandom())
        assertTrue(leaf.notAfter.time <= m.cert.notAfter.time)
        assertTrue(leaf.notAfter.time > System.currentTimeMillis())
    }
}
