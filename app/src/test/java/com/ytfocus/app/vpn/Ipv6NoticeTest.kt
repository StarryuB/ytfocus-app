package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* The IPv6-only notice: once per episode, ended by a start on a network with IPv4. */
class Ipv6NoticeTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class Probe { var shown = 0; var cleared = 0; val flag = MemoryFlag() }
    private fun run(p: Probe, dual: Boolean, fail: Boolean = false) =
        WatchdogRestart.ipv6Notice(dual, p.flag, { p.shown++; if (fail) throw IllegalStateException("post failed") }, { p.cleared++ })

    @Test fun firstStartWithoutIpv4PostsOnce() {
        val p = Probe(); run(p, dual = false)
        assertEquals(1, p.shown); assertTrue(p.flag.shown)
    }

    @Test fun repeatedStartsOnTheSameNetworkDoNotPostAgain() {
        val p = Probe(); repeat(5) { run(p, dual = false) }
        assertEquals(1, p.shown)
    }

    @Test fun aStartWithIpv4ClearsAndEndsTheEpisode() {
        val p = Probe(); run(p, dual = false); run(p, dual = true)
        assertEquals(1, p.cleared); assertFalse(p.flag.shown)
        run(p, dual = false)
        assertEquals("a new episode posts again", 2, p.shown)
    }

    @Test fun aFailedPostIsTriedAgainAtTheNextStart() {
        val p = Probe(); run(p, dual = false, fail = true)
        assertFalse(p.flag.shown)
        run(p, dual = false)
        assertEquals(2, p.shown); assertTrue(p.flag.shown)
    }

    @Test fun aDualStackStartNeverPosts() {
        val p = Probe(); repeat(3) { run(p, dual = true) }
        assertEquals(0, p.shown)
    }
}
