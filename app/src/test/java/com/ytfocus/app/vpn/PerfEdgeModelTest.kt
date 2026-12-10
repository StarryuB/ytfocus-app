package com.ytfocus.app.vpn

import com.ytfocus.app.proxy.BodyBudget
import com.ytfocus.app.proxy.HeapCap
import com.ytfocus.app.proxy.Http1
import com.ytfocus.app.proxy.MAX_HANDLER_THREADS
import com.ytfocus.app.proxy.MAX_MITM_SESSIONS
import com.ytfocus.app.proxy.MAX_TUNNELS
import com.ytfocus.app.proxy.OriginPool
import com.ytfocus.app.proxy.TailBudget
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/**
 * Whole-app worst case at a 96 MiB heap (a 1 GB phone), item by item, locked at 90% of the heap. Theory from constants, NOT measured; (e) rows are estimates. NOT COMPILED, NOT RUN.
 * Same model as the heap-size table, itemized for the smallest heap inside the envelope. The OriginPool row (idle origin TLS sockets) is named on its own. docs/MEMORY.md has the same table.
 */
class PerfEdgeModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    private val KiB = 1024L
    @After fun reset() { HeapCap.resetForTest() }

    private val MITM_BUFS = 230 * KiB             /* (e) per session: client and origin buffered streams 8 KiB each, read buffers 64 + 64 + 64 + 16 KiB */
    private val LEAF_CTX = 50 * KiB               /* (e) one leaf certificate context */
    private val IDLE_TLS = 64 * KiB               /* (e) one idle origin TLS socket: TLS engine and socket buffers */
    private val UDP_MISC = (0.6 * MiB).toLong()   /* (e) UDP NAT 64 flows ~8 KiB each, failed memo 256, ICMP limiter 512 keys */
    private val ADDR_SET = (1.6 * MiB).toLong()   /* (e) 2 maps x 8192 YouTube hosts x ~100 B */
    private val DNS_WORKERS = (0.6 * MiB).toLong()/* (e) 8 workers x 64 KiB buffer, 32 queued queries, tun read buffer 32 KiB */
    private val FILTER = 5 * MiB                  /* (e) filter list up to 1 MB, ~4 copies, 20 000 compiled keywords */

    private fun items(heapMiB: Long): LinkedHashMap<String, Long> {
        val heap = heapMiB * MiB
        HeapCap.maxMemory = { heap }
        val flows = TcpBridge.flowLimit(heap).toLong()
        val perFlow = TcpBridge.upWindow(heap) + 2L * TcpBridge.firstFlight(heap) + TcpBridge.readBuffer(heap) + 2L * (2 + DNS_QUERY_MAX)   /* upload queue, first flight with one copy (e), read buffer, DNS framer */
        val lone = HeapCap.cap(Http1.MAX_REWRITE, Http1.HTML_MEM_FACTOR + 1, heap).toLong() * (Http1.HTML_MEM_FACTOR + 1)
        val m = LinkedHashMap<String, Long>()
        m["body budget (covers a lone rewrite)"] = maxOf(BodyBudget.limit(), lone)
        m["tails of streamed pages"] = TailBudget.limit()
        m["bridge flows x (window + 2 x first flight + read buffer + DNS framer)"] = flows * perFlow
        m["small request bodies charged by force"] = MAX_HANDLER_THREADS.toLong() * Http1.SMALL_BODY
        m["MITM session buffers (e)"] = MAX_MITM_SESSIONS * MITM_BUFS
        m["blind tunnels"] = MAX_TUNNELS * 2 * 32 * KiB
        m["leaf certificate contexts (e)"] = MAX_MITM_SESSIONS * LEAF_CTX
        m["OriginPool idle origin TLS sockets (e)"] = OriginPool.MAX_IDLE_TOTAL * IDLE_TLS
        m["UDP NAT, memos, limiter keys (e)"] = UDP_MISC
        m["YouTube address set (e)"] = ADDR_SET
        m["DNS workers (e)"] = DNS_WORKERS
        m["filter list, topics, config (e)"] = FILTER
        return m
    }

    private fun total(heapMiB: Long) = items(heapMiB).values.sum()

    @Test fun at96MiBTheWholeAppStaysUnder90PercentOfTheHeap() {
        val heap = 96L * MiB
        val t = total(96)
        for ((k, v) in items(96)) println("edge96 %-60s %8.2f MiB".format(k, v / MiB.toDouble()))
        println("edge96 total ${t / MiB.toDouble()} MiB = ${t * 100.0 / heap}% of 96 MiB")
        assertTrue("whole-app worst case ${t / MiB.toDouble()} MiB is not under the 96 MiB heap", t <= heap)
        assertTrue("whole-app worst case ${t / MiB.toDouble()} MiB is over 90% of 96 MiB", t <= heap * 9 / 10)
        assertEquals("the model drifted from the documented 71.4 MiB", 71.4, t / MiB.toDouble(), 0.05)
    }

    @Test fun theScaledRowsHaveTheir96MiBValues() {
        val heap = 96L * MiB
        HeapCap.maxMemory = { heap }
        assertEquals(32, TcpBridge.flowLimit(heap))
        assertEquals(24576, TcpBridge.upWindow(heap))
        assertEquals(24576, TcpBridge.firstFlight(heap))
        assertEquals(12288, TcpBridge.readBuffer(heap))
        assertEquals(6 * MiB, TailBudget.limit())
        assertEquals(heap / 5, BodyBudget.limit())
        val lone = HeapCap.cap(Http1.MAX_REWRITE, Http1.HTML_MEM_FACTOR + 1, heap).toLong() * (Http1.HTML_MEM_FACTOR + 1)
        assertTrue("a lone rewrite ($lone) must fit inside the body budget at 96 MiB", lone <= BodyBudget.limit())
    }

    @Test fun theOriginPoolRowIsBoundedByItsOwnConstants() {
        assertEquals(32, OriginPool.MAX_IDLE_TOTAL)
        assertEquals(OriginPool.MAX_IDLE_TOTAL * IDLE_TLS, items(96)["OriginPool idle origin TLS sockets (e)"])
    }

    @Test fun everyItemIsBoundedAndTheTotalNeverShrinksAsTheHeapGrows() {
        var prev = -1L
        for (h in 64L..512L step 8L) {
            val t = total(h)
            assertTrue("negative row at $h", items(h).values.all { it >= 0 })
            assertTrue("worst case must not shrink as the heap grows ($h)", t >= prev)
            prev = t
        }
        for (seed in 1L..200L) { val r = java.util.Random(seed); val a = 64L + r.nextInt(449); val b = 64L + r.nextInt(449)
            assertTrue(total(minOf(a, b)) <= total(maxOf(a, b))) }
    }
}
