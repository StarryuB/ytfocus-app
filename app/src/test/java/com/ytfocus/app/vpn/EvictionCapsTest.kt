package com.ytfocus.app.vpn

import com.ytfocus.app.proxy.MitmFailPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* removeEldestEntry of the two bounded maps that evict their oldest entry once past a cap: MitmFailPolicy (fails, trips, until)
   and UdpNat.failed. Each test fills cap + 1 entries and checks the oldest is gone and the newest stays. */
class EvictionCapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tripPolicy() = MitmFailPolicy(threshold = 1, windowMs = 1_000_000, tunnelMs = 100, maxHosts = 3)
    private fun twoFailPolicy() = MitmFailPolicy(threshold = 2, windowMs = 1_000_000, tunnelMs = 100, maxHosts = 3)

    @Test fun mitm_until_dropsTheOldestHostPastTheCap() {
        val p = tripPolicy()
        for (h in listOf("a", "b", "c", "d")) p.recordHandshakeFailure(h, 0)
        assertEquals(listOf("b", "c", "d"), p.tunnelledHosts(1))
        assertFalse("oldest host is forgotten", p.shouldTunnel("a", 1))
        assertTrue("newest host stays", p.shouldTunnel("d", 1))
    }

    @Test fun mitm_trips_dropsTheOldestHostPastTheCap() {
        val p = tripPolicy()
        for (h in listOf("a", "b", "c", "d")) p.recordHandshakeFailure(h, 0)
        // d kept its trip count: second trip pauses 200 ms, so it is still paused at 250
        p.recordHandshakeFailure("d", 100)
        assertTrue("newest keeps its escalation", p.shouldTunnel("d", 250))
        // a lost its trip count: starts again at 100 ms, so the pause is over at exactly 100
        p.recordHandshakeFailure("a", 0)
        assertFalse("oldest restarts at the first step", p.shouldTunnel("a", 100))
    }

    @Test fun mitm_fails_dropsTheOldestHostPastTheCap() {
        val p = twoFailPolicy()
        for (h in listOf("a", "b", "c", "d")) p.recordHandshakeFailure(h, 0)
        assertTrue("newest kept its first failure", p.recordHandshakeFailure("d", 1))
        assertTrue("c kept its first failure", p.recordHandshakeFailure("c", 1))
        assertFalse("oldest lost its first failure", p.recordHandshakeFailure("a", 1))
    }

    @Test fun mitm_exactlyTheCapKeepsEveryHost() {
        val p = twoFailPolicy()
        for (h in listOf("a", "b", "c")) p.recordHandshakeFailure(h, 0)
        assertTrue(p.recordHandshakeFailure("a", 1))
        assertTrue(p.recordHandshakeFailure("b", 1))
        assertTrue(p.recordHandshakeFailure("c", 1))
    }

    private fun nat(maxFailMemo: Int, creates: IntArray): UdpNat<Int> =
        UdpNat(8, 60_000, { _ -> creates[0]++; null }, { }, failBackoffMs = 1_000, maxFailMemo = maxFailMemo)

    private fun key(i: Int) = UdpNat.Key(1000 + i, 1, 53)

    @Test fun udpNat_failMemo_dropsTheOldestTuplePastTheCap() {
        val c = intArrayOf(0)
        val n = nat(2, c)
        for (i in 1..3) assertEquals(null, n.get(key(i), 0))
        assertEquals(3, c[0])
        assertEquals(null, n.get(key(3), 10)); assertEquals("newest is still backed off", 3, c[0])
        assertEquals(null, n.get(key(2), 10)); assertEquals("second newest is still backed off", 3, c[0])
        assertEquals(null, n.get(key(1), 10)); assertEquals("oldest was forgotten, so it is retried", 4, c[0])
    }

    @Test fun udpNat_failMemo_exactlyTheCapKeepsEveryTuple() {
        val c = intArrayOf(0)
        val n = nat(2, c)
        for (i in 1..2) n.get(key(i), 0)
        n.get(key(1), 10); n.get(key(2), 10)
        assertEquals(2, c[0])
    }
}
