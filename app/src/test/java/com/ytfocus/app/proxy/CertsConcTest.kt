package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class CertsConcTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun certs(): Certs {
        val d = File.createTempFile("ytfconc", "").let { it.delete(); it.mkdirs(); it }
        return Certs(generateCa(d, File(d, "k"), File(d, "c")))
    }

    /* six connections to a host seen for the first time: one leaf is forged, all six get the same context */
    @Test fun sameHostSixThreadsForgeOnce() {
        val c = certs()
        val pool = Executors.newFixedThreadPool(6)
        val start = CountDownLatch(1)
        val futs = (1..6).map { pool.submit<Any> { start.await(60, TimeUnit.SECONDS); c.serverContext("www.youtube.com") } }
        start.countDown()
        val got = futs.map { it.get(30, TimeUnit.SECONDS) }
        pool.shutdownNow()
        assertEquals("duplicate forge for one host", 1, c.forgedCount.get())
        assertTrue("the six callers got different contexts", got.all { it === got[0] })
    }

    /* hosts that were never seen before must not grow the cache without limit */
    @Test fun contextCacheIsBounded() {
        val c = certs()
        repeat(MAX_CONTEXTS + 50) { c.serverContext("h$it.youtube.com") }
        assertTrue("contexts=${c.contextCount()}", c.contextCount() <= MAX_CONTEXTS)
    }
}
