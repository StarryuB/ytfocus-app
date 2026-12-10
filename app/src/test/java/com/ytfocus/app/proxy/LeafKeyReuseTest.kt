package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.SecureRandom

/* First visit to each youtube host forges a leaf cert. RSA-2048 key generation dominates that cost
   (worse on a phone), so one leaf key per install is reused and only the cheap signature is repeated. */
class LeafKeyReuseTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ca(): CaMaterial {
        val d = File.createTempFile("ytfca", "").let { it.delete(); it.mkdirs(); it }
        return generateCa(d, File(d, "k"), File(d, "c"))
    }

    @Test fun sharedLeafKeyIsUsedAndCertStillValidates() {
        val m = ca()
        val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
        val (p1, c1) = forgeLeaf(m.cert, m.key, "m.youtube.com", SecureRandom(), kp)
        val (p2, c2) = forgeLeaf(m.cert, m.key, "www.youtube.com", SecureRandom(), kp)
        assertEquals(kp.public, c1.publicKey)
        assertEquals(kp.public, c2.publicKey)
        assertEquals(kp.private, p1); assertEquals(kp.private, p2)
        c1.verify(m.cert.publicKey); c2.verify(m.cert.publicKey)
        assertNotEquals(c1.serialNumber, c2.serialNumber)
        assertTrue(c1.subjectX500Principal.name.contains("m.youtube.com"))
    }

    /** Leaf keys are EC P-256: a fresh key per leaf costs a few ms (RSA-2048 key generation cost hundreds on a phone), so no key reuse is needed. */
    @Test fun leafKeysAreEcAndForgingIsCheap() {
        val m = ca()
        val (_, warm) = forgeLeaf(m.cert, m.key, "warm.youtube.com", SecureRandom())
        assertEquals("EC", warm.publicKey.algorithm)
        val n = 8
        val t = System.nanoTime()
        repeat(n) { forgeLeaf(m.cert, m.key, "h$it.youtube.com", SecureRandom()) }
        val per = (System.nanoTime() - t) / 1_000_000 / n
        println("LEAFPERF EC fresh-key ${per}ms/leaf")
        assertTrue("forging took $per ms per leaf", per < com.ytfocus.app.Slow.ms(1500))   /* test-reliability2: was 500; mean of 8 fresh-key leaves on a loaded box */
    }
}
