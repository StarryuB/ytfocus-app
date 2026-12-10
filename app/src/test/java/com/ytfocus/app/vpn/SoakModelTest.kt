package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Pure model of what a 48 h run can hold, from the real caps. The caps are READ FROM THE SOURCE, so a changed constant fails here
 * and the model must be revisited. The model is theory: per-flow thread/FD counts are read from the code (see comments), the fixed part and
 * the stack size are assumptions. Real values need a rig run (heap-probe).
 */
class SoakModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/" + p) }.first { it.exists() }.readText()
    private fun cap(p: String, name: String): Long {
        val m = Regex("""$name\s*=\s*([0-9_ *L]+)""").find(src(p)) ?: throw IllegalStateException("constant $name not found in $p")
        return m.groupValues[1].trim().split("*").map { it.trim().removeSuffix("L").replace("_", "").toLong() }.reduce { a, b -> a * b }
    }

    class Caps(val flows: Int, val tunnels: Int, val udpFlows: Int, val rewrite: Long, val tail: Long, val idleOrigin: Int)
    private fun caps() = Caps(
        cap("vpn/TcpBridge.kt", "MAX_FLOWS").toInt(), cap("proxy/SlowGuards.kt", "MAX_TUNNELS").toInt(), cap("vpn/YtVpnService.kt", "MAX_UDP_FLOWS").toInt(),
        cap("proxy/Http1.kt", "MAX_REWRITE"), cap("proxy/Http1.kt", "TAIL_CAP"), cap("proxy/OriginPool.kt", "MAX_IDLE_TOTAL").toInt())

    /* from code: a TCP flow = bridge worker (ytf-tcp) + pumpUp thread + one proxy handler thread; a tunnel adds tunnel-up. UDP: one ytf-udp worker per flow.
       Fixed: dns pool 8, udp sweeper 1, plus ASSUMED 12 (proxy accept, tun, recover, netchange, prewarm, main, binder, ...). */
    private val THREADS_PER_FLOW = 3; private val FIXED_THREADS = 8 + 1 + 12
    /* from code: per flow bridge->proxy socket (1) and proxy accept side (1); a tunnel or pooled origin adds the origin socket (1). Fixed ASSUMED 20 (tun, epoll, dex/apk, logs). */
    private val FDS_PER_FLOW = 2; private val FIXED_FDS = 20

    fun threadCeiling(c: Caps) = c.flows * THREADS_PER_FLOW + c.tunnels + c.udpFlows + FIXED_THREADS
    fun fdCeiling(c: Caps) = c.flows * FDS_PER_FLOW + c.tunnels + c.idleOrigin + c.udpFlows + FIXED_FDS

    /** Little's law: connections per hour and mean lifetime give the mean open flows; the cap bounds the burst, so 48 h cannot raise the level. */
    fun openFlows(perHour: Double, lifetimeSec: Double, cap: Int) = minOf(cap.toDouble(), perHour / 3600.0 * lifetimeSec)
    fun threadsAt(c: Caps, perHour: Double, lifetimeSec: Double, hours: Int): Double {
        @Suppress("UNUSED_PARAMETER") val h = hours   /* the hours do not enter: no per-hour accumulation is modelled because every pool is bounded */
        return openFlows(perHour, lifetimeSec, c.flows) * THREADS_PER_FLOW + FIXED_THREADS
    }
    /** Worst case for rewrite buffers: every tunnel holding the largest body at once (HTML cap and tail cap), a bound not a forecast. */
    fun rewriteHeapCeiling(c: Caps) = c.tunnels.toLong() * c.rewrite

    @Test fun capsAreReadFromSource() {
        val c = caps()
        assertEquals(256, c.flows); assertEquals(128, c.tunnels); assertEquals(64, c.udpFlows)
        assertEquals(6L * 1024 * 1024, c.rewrite); assertEquals(4L * 1024 * 1024, c.tail); assertEquals(32, c.idleOrigin)
    }

    @Test fun modelCeilings() {
        val c = caps()
        assertEquals(256 * 3 + 128 + 64 + 21, threadCeiling(c))   /* 981 */
        assertEquals(256 * 2 + 128 + 32 + 64 + 20, fdCeiling(c))  /* 756 */
    }

    @Test fun fortyEightHoursDoNotRaiseTheLevel() {
        val c = caps()
        val a = threadsAt(c, 3600.0, 20.0, 1); val b = threadsAt(c, 3600.0, 20.0, 48)
        assertEquals(a, b, 0.0)
        assertTrue(threadsAt(c, 1e9, 600.0, 48) <= threadCeiling(c))
        assertEquals(21.0 + 3.0 * 20, a, 1e-9)
    }

    @Test fun burstIsBoundedByTheFlowCap() {
        assertEquals(256.0, openFlows(1e9, 600.0, 256), 0.0)
        assertEquals(10.0, openFlows(1800.0, 20.0, 256), 1e-9)   /* 1800/h x 20 s = 10 open */
    }

    @Test fun rewriteHeapBoundIsFarAboveAnAndroidHeapSoItIsNotTheOnlyGuard() {
        /* 128 x 6 MiB = 768 MiB: only the rewrite gate and the body budgets keep the heap down. The model pins that fact so nobody reads the cap as a heap limit. */
        assertEquals(768L * 1024 * 1024, rewriteHeapCeiling(caps()))
    }

    @Test fun threadCeilingIsAboveTheRigTargetOf900() {
        /* r11c has no ytf-thread chain: the ceiling is 981 here (flows 256, tunnels 128, UDP 64). This test documents the gap; it is not a pass condition for 900. */
        assertTrue(threadCeiling(caps()) > 900)
    }
}
