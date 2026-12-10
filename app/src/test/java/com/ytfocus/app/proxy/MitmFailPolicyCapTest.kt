package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** NOT COMPILED, NOT RUN. The per-host tables of MitmFailPolicy must have a cap: the host is any name under youtube.com that reaches the proxy (FilterConfig.isTarget), and a failure entry lives until a success or a tunnel pause for that same host. */
class MitmFailPolicyCapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun size(p: MitmFailPolicy, field: String): Int {
        val f = MitmFailPolicy::class.java.getDeclaredField(field); f.isAccessible = true
        return (f.get(p) as Map<*, *>).size
    }

    @Test fun oneFailureEachForManyHostsStaysUnderTheCap() {
        val p = MitmFailPolicy()
        for (i in 0 until 5000) p.recordHandshakeFailure("h$i.youtube.com", 1_000L + i)
        assertTrue("failure table holds ${size(p, "fails")} hosts", size(p, "fails") <= 256)
    }

    @Test fun manyHostsPausedStaysUnderTheCap() {
        val p = MitmFailPolicy()
        for (i in 0 until 5000) repeat(3) { p.recordHandshakeFailure("h$i.youtube.com", 1_000L + i) }
        assertTrue("pause table holds ${size(p, "until")} hosts", size(p, "until") <= 256)
    }

    @Test fun theNewestPausedHostsAreKeptAndThreeFailuresStillPause() {
        val p = MitmFailPolicy()
        for (i in 0 until 1000) repeat(3) { p.recordHandshakeFailure("h$i.youtube.com", 1_000L + i) }
        assertTrue(p.shouldTunnel("h999.youtube.com", 2_000L))
        assertFalse("the oldest was dropped by the cap", p.shouldTunnel("h0.youtube.com", 2_000L))
        val q = MitmFailPolicy()
        assertFalse(q.recordHandshakeFailure("www.youtube.com", 10L)); assertFalse(q.recordHandshakeFailure("www.youtube.com", 20L))
        assertTrue(q.recordHandshakeFailure("www.youtube.com", 30L))
        assertEquals(listOf("www.youtube.com"), q.tunnelledHosts(40L))
    }
}
