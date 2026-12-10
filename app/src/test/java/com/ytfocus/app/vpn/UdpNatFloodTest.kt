package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException

/**
 * Holes in the UDP NAT table and the DNS / ICMP paths around it that UdpNatTest does not cover (it covers the global cap,
 * LRU, idle sweep and a flood of distinct ports). Pure: no sockets, the caller supplies create and close.
 */
class UdpNatFloodTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun key(src: Int, dst: Int = 1, port: Int = 443) = UdpNat.Key(src, dst, port)

    /**
     * HOLE 1: get() evicts the oldest flow BEFORE create(). When create fails (fd exhausted, no source address yet) the eviction
     * already happened, so a stream of packets to un-openable tuples drains the whole table of live flows one packet at a time.
     */
    @Test fun flowsThatCannotBeOpenedNeverEvictLiveOnes() {
        val closed = mutableListOf<Int>()
        val n = UdpNat<Int>(128, 30_000, { if (it.dstPort == 9) null else it.srcPort }, { closed += it })
        for (p in 1..128) n.get(key(p), p.toLong())
        for (i in 0 until 500) n.get(key(5000 + i, 7, 9), 1_000L + i)
        assertEquals("live flows closed by failed opens: $closed", emptyList<Int>(), closed)
        assertEquals(128, n.size)
    }

    /**
     * HOLE 2: one local app (one source port) sending to thousands of destinations takes every slot and, being the newest, evicts
     * every other app's flow. A per-source-port share (default max(8, maxFlows / 4) = 32 of 128) keeps its flood to its own slots.
     */
    @Test fun oneSourcePortCannotEvictAnotherPortsFlows() {
        val closed = mutableListOf<Int>()
        val n = UdpNat<Int>(128, 30_000, { it.srcPort }, { closed += it })
        for (p in 1000..1009) n.get(key(p), p.toLong())
        for (d in 1..1000) n.get(key(7, d), 2_000L + d)
        assertEquals("the other ports' flows must all survive, closed=$closed", emptyList<Int>(), closed.filter { it in 1000..1009 })
        assertTrue("size ${n.size}", n.size <= 10 + 32)
    }

    /** HOLE 3: a tuple whose open failed is retried on EVERY packet (a socket attempt plus a Log.w each). It waits a short backoff instead; a flood of different failing tuples keeps the memo bounded. */
    @Test fun aFailedOpenIsNotRetriedOnEveryPacket() {
        var made = 0
        val n = UdpNat<Int>(8, 30_000, { made++; null }, {})
        for (t in 0 until 100) n.get(key(1), t.toLong())
        assertTrue("create was called $made times in 100 ms", made <= 1)
        n.get(key(1), 1_500)
        assertEquals("after the backoff it tries again", 2, made)
        for (i in 0 until 5000) n.get(key(10 + i), 10_000L + i)
        assertTrue("every distinct key was tried once", made <= 2 + 5000)
    }

    /** HOLE 4: only packets FROM the client refresh a flow; replies do not. A flow that carries server-to-client traffic for 30 s (client silent) is swept while busy. touch() is what the reader thread calls. */
    @Test fun repliesKeepAFlowAlive() {
        val closed = mutableListOf<Int>()
        val n = UdpNat<Int>(8, 30_000, { it.srcPort }, { closed += it })
        n.get(key(1), 0)
        n.touch(key(1), 20_000)
        assertEquals(0, n.sweep(31_000)); assertEquals(emptyList<Int>(), closed)
        assertEquals(1, n.sweep(51_000))
        n.touch(key(99), 60_000)   /* an unknown key is ignored */
        assertEquals(0, n.size)
    }

    /** HOLE 5: dnsPool was newFixedThreadPool(8): an unbounded queue. With the upstream dead (3 s per query) a flood queues without limit and answers arrive after the client gave up. */
    @Test fun dnsPoolHasABoundedQueueAndStaleQueriesAreSkipped() {
        val pool = boundedDnsPool(2, 3)
        val gate = CountDownLatch(1)
        try {
            val running = CountDownLatch(2)
            repeat(2) { pool.execute { running.countDown(); gate.await() } }
            assertTrue("both workers took their task (the queue is empty)", running.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS))
            repeat(3) { pool.execute { } }
            try { pool.execute { }; fail("the 6th task must be rejected, the queue is full") } catch (_: RejectedExecutionException) { }
            assertEquals(3, pool.queue.size)
        } finally { gate.countDown(); pool.shutdownNow() }
        assertTrue(dnsFresh(0, DNS_MAX_AGE_MS)); assertFalse(dnsFresh(0, DNS_MAX_AGE_MS + 1)); assertFalse("a clock that went back is stale", dnsFresh(10, 5))
    }

    /** HOLE 6: every dropped QUIC / unknown packet gets its own ICMP unreachable written to tun0 from the tun thread. The first per tuple is what makes the client fall back; repeats within the gap are not needed. */
    @Test fun icmpUnreachableIsRateLimitedPerTupleAndTheTableIsBounded() {
        val l = IcmpLimiter(minGapMs = 200, maxKeys = 512)
        val k = key(1, 2, 443)
        assertTrue(l.allow(k, 0)); assertFalse(l.allow(k, 100)); assertTrue(l.allow(k, 200)); assertTrue("another tuple is independent", l.allow(key(2, 2, 443), 201))
        assertTrue("a clock that went back is allowed, not stuck", l.allow(k, 50))
        for (i in 0 until 10_000) l.allow(key(i, i, 443), 1_000L + i)
        assertTrue("table ${l.size}", l.size <= 512)
    }
}
