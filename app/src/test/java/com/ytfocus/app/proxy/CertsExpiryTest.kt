package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* A running VPN keeps the per-host leaf contexts in memory. When the leaf (never longer than the CA) runs out,
   the cached context must not be served again: the handshake would fail with an expired certificate until the app restarts. */
class CertsExpiryTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytfexp", "").let { it.delete(); it.mkdirs(); it }

    @Test fun cachedLeafContextIsNotServedAfterTheCaHasExpired() {
        val d = tmp()
        val m = generateCa(d, File(d, "k"), File(d, "c"), System.currentTimeMillis(), validityMs = 3000)
        val certs = Certs(m)
        certs.serverContext("www.youtube.com")      // forged and cached while the CA is valid
        Thread.sleep(3600)
        assertTrue(m.cert.notAfter.time < System.currentTimeMillis())
        val r = runCatching { certs.serverContext("www.youtube.com") }
        assertTrue("an expired leaf was served from the cache (forgedCount=${certs.forgedCount.get()})", r.isFailure)
    }
}
