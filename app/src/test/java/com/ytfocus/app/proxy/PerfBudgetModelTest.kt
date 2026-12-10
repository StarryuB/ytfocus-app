package com.ytfocus.app.proxy

import com.ytfocus.app.vpn.TcpBridge
import org.junit.Assert.*
import org.junit.Test

/**
 * Seeded, no threads: every pool filled at once, heap summed from the constants. NOT COMPILED, NOT RUN.
 * Counted from the code (constants): body budget, tails, per-flow upload queue (queued + len <= 65535), worker first flight (<= 32 KiB read, copied once more), DNS-over-TCP framer (the bridge now caps a query at 4096; this model keeps the old 2 + 65535 bound, buffer doubling to 128 KiB, as a safe over-count), blind tunnel buffers.
 * ESTIMATES (not measured): TLS engine and BufferedInputStream per MITM session, tunnel buffer count, the JVM object overhead. The test JVM heap (maxHeapSize 1536m) is not the phone heap; the phone heap is read as 256 MiB (the figure the caps are written for) and 128 MiB (a small device).
 */
class PerfBudgetModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    private val UPLOAD_Q = 65_535L
    private val FIRST_FLIGHT = 2 * 32 * 1024L
    private val WORKER_BUF = 16 * 1024L
    private val DNS_FRAMER = 128 * 1024L
    private val TUNNEL_BUFS = 2 * 32 * 1024L
    private val MITM_EST = 64 * 1024L

    private class Load(val flows: Int, val dnsFlows: Int, val tunnels: Int, val mitm: Int, val lone: Boolean, val tail: Boolean)

    private fun heap(l: Load): Long {
        val body = if (l.lone) Http1.MAX_REWRITE * (Http1.HTML_MEM_FACTOR + 1) else BodyBudget.limit()
        val tails = if (l.tail) TailBudget.limit() else 0L
        return body + tails + l.flows * (UPLOAD_Q + FIRST_FLIGHT + WORKER_BUF) + l.dnsFlows * DNS_FRAMER + l.tunnels * TUNNEL_BUFS + l.mitm * MITM_EST
    }

    private val worst = Load(TcpBridge.MAX_FLOWS, TcpBridge.MAX_FLOWS, MAX_TUNNELS, MAX_MITM_SESSIONS, true, true)

    @Test fun seededLoadsNeverPassTheWorstCase() {
        val w = heap(worst)
        for (seed in 1L..5000L) {
            val r = java.util.Random(seed)
            val fl = r.nextInt(TcpBridge.MAX_FLOWS + 1)
            val l = Load(fl, r.nextInt(fl + 1), r.nextInt(MAX_TUNNELS + 1), r.nextInt(MAX_MITM_SESSIONS + 1), r.nextBoolean(), r.nextBoolean())
            assertTrue("seed $seed", heap(l) <= w)
        }
    }

    @Test fun worstCaseFitsA256MiBHeapWithRoomForTheApp() {
        val w = heap(worst)
        println("perf-budget worst case = ${w / MiB} MiB (${w * 100 / (256 * MiB)}% of 256 MiB, ${w * 100 / (128 * MiB)}% of 128 MiB)")
        assertTrue("worst ${w / MiB} MiB is over 65% of 256 MiB", w <= 256 * MiB * 65 / 100)
    }

    @Test fun theBodyPartIsTheOnlyPartThatScalesWithTheHeap() {
        /* The configured LIMITs stay 40 and 16 MiB (the effective ones follow the heap, see BudgetHeapScaleTest); the per-flow queues are fixed. */
        val src = java.io.File("src/main/java/com/ytfocus/app/proxy/Http1.kt").readText().replace(Regex("\\s+"), "")
        assertTrue(src.contains("@JvmField@VolatilevarLIMIT=40L*1024*1024"))
        assertTrue(src.contains("@JvmField@VolatilevarLIMIT=16L*1024*1024"))
    }

    @Test fun threadAndFdSumsAreTheExistingCeilingsPlusNothingNew() {
        /* handler pool = tunnels + MITM + 64; bridge = 2 threads per flow; the tunnel-up thread per tunnel is already in ThreadFdCeilingTest */
        assertEquals(256, TcpBridge.MAX_FLOWS); assertEquals(128, MAX_TUNNELS); assertEquals(64, MAX_MITM_SESSIONS)
        assertEquals(128 + 64 + 64, MAX_HANDLER_THREADS)
    }
}
