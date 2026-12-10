package com.ytfocus.app.vpn

import com.ytfocus.app.proxy.BodyBudget
import com.ytfocus.app.proxy.HeapCap
import com.ytfocus.app.proxy.Http1
import com.ytfocus.app.proxy.TailBudget
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/**
 * Flow limit and upload window follow the heap; below 128 MiB the first flight, read buffer, tail floor and lone-rewrite share tighten too. Worst case summed from the constants (theory, not measured). NOT COMPILED, NOT RUN.
 * Rows other than the per-flow ones are the whole-app table: 30.4 MiB of forced small bodies, MITM buffers and tunnels, 12.9 MiB of small items.
 */
class FlowScaleHeapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    @After fun reset() { HeapCap.resetForTest() }

    private fun worst(heapMiB: Long): Double {
        val heap = heapMiB * MiB
        HeapCap.maxMemory = { heap }
        val lone = HeapCap.cap(Http1.MAX_REWRITE, Http1.HTML_MEM_FACTOR + 1, heap).toDouble() * (Http1.HTML_MEM_FACTOR + 1)
        val body = maxOf(BodyBudget.limit().toDouble(), lone)
        val flows = TcpBridge.flowLimit(heap).toDouble()
        val perFlow = TcpBridge.upWindow(heap) + 2 * TcpBridge.firstFlight(heap) + TcpBridge.readBuffer(heap) + 2 * (2 + DNS_QUERY_MAX)   /* upload queue, first flight with its copy (e), read buffer, DNS framer */
        return (body + TailBudget.limit() + flows * perFlow + 30.4 * MiB + 12.9 * MiB) / MiB
    }

    @Test fun at128MiBTheWorstCaseIsUnder75PercentOfTheHeap() {
        val w = worst(128)
        println("flow-scale worst case at 128 MiB: $w MiB (${w * 100 / 128}%)")
        assertTrue("worst ${w} MiB is over 75% of 128 MiB", w <= 128 * 0.75)
    }

    @Test fun at96MiBTheWorstCaseIsUnder75PercentOfTheHeap() {
        val w = worst(96)
        println("flow-scale worst case at 96 MiB: $w MiB (${w * 100 / 96}%)")
        assertTrue("worst ${w} MiB is over 75% of 96 MiB", w <= 96 * 0.75)
        assertEquals(32, TcpBridge.flowLimit(96 * MiB))
        assertEquals(24576, TcpBridge.upWindow(96 * MiB))
        assertEquals(24576, TcpBridge.firstFlight(96 * MiB))
        assertEquals(12288, TcpBridge.readBuffer(96 * MiB))
    }

    @Test fun atOrAbove128MiBNothingTightens() {
        for (h in listOf(128L, 160L, 192L, 224L, 256L)) {
            val heap = h * MiB
            HeapCap.maxMemory = { heap }
            assertEquals("$h first flight", 32768, TcpBridge.firstFlight(heap))
            assertEquals("$h read buffer", 16384, TcpBridge.readBuffer(heap))
            assertEquals("$h tails", minOf(16L * MiB, heap / 16), TailBudget.limit())
            assertEquals("$h lone room keeps 40 percent", minOf(6L * MiB, (heap / 5 * 2 - 16L * MiB) / 9), HeapCap.cap(Http1.MAX_REWRITE, Http1.HTML_MEM_FACTOR + 1, heap).toLong())
        }
    }

    @Test fun atOrAbove256MiBNothingChanges() {
        for (h in listOf(256L, 300L, 512L, 1536L)) {
            val heap = h * MiB
            assertEquals(256, TcpBridge.flowLimit(heap)); assertEquals(65535, TcpBridge.upWindow(heap))
        }
        assertEquals("the whole-app total at 256 MiB stays about 151", 151.3, worst(256), 0.5)
    }

    @Test fun seededHeapsKeepTheBoundsAndAreMonotone() {
        var pf = 0; var pw = 0; var prb = 0; var pff = 0
        for (h in 16L..2048L) {
            val heap = h * MiB
            val f = TcpBridge.flowLimit(heap); val w = TcpBridge.upWindow(heap)
            assertTrue("flows at $h", f in 32..256); assertTrue("window at $h", w in 16384..65535)
            val rb = TcpBridge.readBuffer(heap); val ff = TcpBridge.firstFlight(heap)
            assertTrue("read buffer at $h", rb in 8192..16384); assertTrue("first flight at $h", ff in 16384..32768)
            assertTrue("flow limit must not shrink as the heap grows ($h)", f >= pf); assertTrue("window must not shrink ($h)", w >= pw)
            assertTrue("read buffer must not shrink ($h)", rb >= prb); assertTrue("first flight must not shrink ($h)", ff >= pff)
            pf = f; pw = w; prb = rb; pff = ff
        }
        for (seed in 1L..500L) { val r = java.util.Random(seed); val a = 16L + r.nextInt(2033); val b = 16L + r.nextInt(2033); val lo = minOf(a, b); val hi = maxOf(a, b)
            assertTrue(TcpBridge.flowLimit(lo * MiB) <= TcpBridge.flowLimit(hi * MiB)); assertTrue(TcpBridge.upWindow(lo * MiB) <= TcpBridge.upWindow(hi * MiB))
            assertTrue(TcpBridge.readBuffer(lo * MiB) <= TcpBridge.readBuffer(hi * MiB)); assertTrue(TcpBridge.firstFlight(lo * MiB) <= TcpBridge.firstFlight(hi * MiB)) }
    }

    @Test fun theBridgeUsesTheScaledLimits() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")
        assertTrue(s.contains("PacketGuard.admitFlow(flows.size,flowLimit())"))
        assertTrue(s.contains("f.queued.get()+len>upWindow()"))
        assertTrue(s.contains("funadvWindow():Int{valw=upWindow();return(w-queued.get()).coerceIn(0,w)}"))   /* flat form has no whitespace */
        assertFalse("no fixed 65535 left in the queue rules", s.contains("queued.get()+len>65535"))
        assertTrue(s.contains("b.size>firstFlight()"))
        assertTrue(s.contains("ByteArray(readBuffer())"))
    }
}
