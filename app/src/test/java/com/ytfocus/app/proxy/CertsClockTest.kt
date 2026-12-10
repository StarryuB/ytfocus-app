package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Written, NOT run (gradle paused). Pairs with tools/MitmSelfCheck.java (real BouncyCastle, same builders). */
class CertsClockTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val day = 24L * 3600 * 1000

    @Test fun caStaysWhenTheClockIsBehind() {
        val t = 1_800_000_000_000L
        val dir = tmp.newFolder()
        val m = generateCa(dir, java.io.File(dir, "key.der"), java.io.File(dir, "cert.der"), nowMs = t)
        for (off in listOf(-2 * day, -400 * day)) {
            assertNotNull("clock at $off", parseCaAt(m.key.encoded, m.cert.encoded, t + off))
        }
    }

    @Test fun caIsStillRejectedAfterItsEndDate() {
        val t = 1_800_000_000_000L
        val dir = tmp.newFolder()
        val m = generateCa(dir, java.io.File(dir, "key.der"), java.io.File(dir, "cert.der"), nowMs = t)
        var threw = false
        try { parseCaAt(m.key.encoded, m.cert.encoded, t + 800 * day) } catch (e: java.security.cert.CertificateExpiredException) { threw = true }
        assertTrue(threw)
    }

    @Test fun leafForgedAheadOfTheClockIsForgedAgain() {
        val t = 1_800_000_000_000L
        val dir = tmp.newFolder()
        val m = generateCa(dir, java.io.File(dir, "key.der"), java.io.File(dir, "cert.der"), nowMs = t - 400 * day)
        var now = t
        val certs = Certs(m, clock = { now })
        certs.serverContext("m.youtube.com")
        assertEquals(1, certs.forgedCount.get())
        now = t - 2 * day   /* clock corrected backwards by more than the 1 day backdate */
        certs.serverContext("m.youtube.com")
        assertEquals(2, certs.forgedCount.get())
    }
}
