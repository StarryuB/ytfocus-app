package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class UdpNatTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun nat(max: Int = 3, idle: Long = 30_000, closed: MutableList<Int> = mutableListOf(), made: MutableList<Int> = mutableListOf()) =
        UdpNat<Int>(max, idle, { made += it.srcPort; it.srcPort }, { closed += it })

    @Test fun sameTupleReusesFlow() {
        val made = mutableListOf<Int>(); val n = nat(made = made)
        val k = UdpNat.Key(5000, 1, 443)
        assertEquals(5000, n.get(k, 0)); assertEquals(5000, n.get(k, 10)); assertEquals(1, made.size)
    }
    @Test fun differentTuplesAreDifferentFlows() {
        val made = mutableListOf<Int>(); val n = nat(max = 10, made = made)
        n.get(UdpNat.Key(1, 1, 443), 0); n.get(UdpNat.Key(1, 2, 443), 0); n.get(UdpNat.Key(1, 1, 444), 0); n.get(UdpNat.Key(2, 1, 443), 0)
        assertEquals(4, n.size)
    }
    @Test fun idleFlowsExpireAndActiveOnesStay() {
        val closed = mutableListOf<Int>(); val n = nat(closed = closed)
        n.get(UdpNat.Key(1, 1, 1), 0); n.get(UdpNat.Key(2, 1, 1), 0)
        n.get(UdpNat.Key(2, 1, 1), 20_000) // traffic keeps it alive
        assertEquals(1, n.sweep(31_000)); assertEquals(listOf(1), closed); assertEquals(1, n.size)
        assertEquals(1, n.sweep(51_000)); assertEquals(0, n.size)
    }
    @Test fun capEvictsLeastRecentlyUsed() {
        val closed = mutableListOf<Int>(); val n = nat(max = 3, closed = closed)
        for (p in 1..3) n.get(UdpNat.Key(p, 1, 1), p.toLong())
        n.get(UdpNat.Key(1, 1, 1), 10) // 1 is now most recent; 2 is the oldest
        n.get(UdpNat.Key(4, 1, 1), 11)
        assertEquals(listOf(2), closed); assertEquals(3, n.size)
    }
    @Test fun floodNeverExceedsCap() {
        val closed = mutableListOf<Int>(); val n = nat(max = 128, closed = closed)
        for (p in 1..10_000) n.get(UdpNat.Key(p, p, 443), p.toLong())
        assertEquals(128, n.size); assertEquals(10_000 - 128, closed.size)
    }
    @Test fun failedCreateIsNotStored() {
        val n = UdpNat<Int>(3, 1000, { null }, {})
        assertNull(n.get(UdpNat.Key(1, 1, 1), 0)); assertEquals(0, n.size)
    }
    @Test fun closeAllClosesEverything() {
        val closed = mutableListOf<Int>(); val n = nat(closed = closed)
        n.get(UdpNat.Key(1, 1, 1), 0); n.get(UdpNat.Key(2, 1, 1), 0); n.closeAll()
        assertEquals(2, closed.size); assertEquals(0, n.size)
    }
}
