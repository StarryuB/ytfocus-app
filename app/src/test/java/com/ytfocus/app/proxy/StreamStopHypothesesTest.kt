package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/**
 * Rig T12c, measured: the CLIENT stops reading after about 2 MB for P seconds (zero window toward the app). 40 MB: P=30 s passes 3/3;
 * P=35, 40, 43, 45, 50 s fail 5/5 about 3-6 ms after the client reads again, cut at 6.3-6.8 MB (what the pipeline buffered).
 * 7 MiB: P=30 passes, P=45 fails. 5 MiB, P=45 passes (fits the buffers). OFF passes P=45.
 * So the closer sits in 30 s < T <= 35 s of a BLOCKED WRITE, ON only.
 *
 * Each timer that can end a stream is a predicate over the two scenarios, built from the real constants:
 *  - clientStall(P): the proxy is blocked writing toward the app; nobody reads the origin socket.
 *  - originSilent(P): the proxy is waiting to read and the origin sends nothing.
 * A timer fits the rig only if it fires for clientStall at 35 s and not at 30 s. The original origin-timeout idea (ORIGIN_READ_TIMEOUT_MS)
 * is refuted by the measurement: it is a read timeout and nothing reads the origin while the write is blocked.
 */
class StreamStopHypothesesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /** Every 30..35 s constant or implicit 30 s found in main code, with the scenario it can act in. zeroWindowKillMs is 300_000 in TcpBridge (checked by its own test). */
    private val clientStall: Map<String, (Long) -> Boolean> = mapOf(
        "StallGuardOut MITM_WRITE_STALL_MS" to { p -> p >= MITM_WRITE_STALL_MS },
        "MITM_IDLE_MS (read idle, not armed while writing)" to { _ -> false },
        "BODY_TOTAL_MS (held bodies only)" to { p -> p > BODY_TOTAL_MS },
        "ORIGIN_READ_TIMEOUT_MS (a read; none in progress)" to { _ -> false },
        "OriginPool idleTtlMs 30 s + sweep 10 s (idle pool only; borrowed socket is not in it)" to { _ -> false },
        "CLIENT_HEAD_READ_MS 30 s (head phase only)" to { _ -> false },
        "PLAIN_READ_TIMEOUT_MS 30 s (plain HTTP fallback only)" to { _ -> false },
        "TcpBridge dnsTcpIdleMs 30 s (port 53 flows only)" to { _ -> false },
        "UDP_IDLE_MS 30 s (UDP only)" to { _ -> false },
        "TcpBridge idleKillMs (bridge read loop is not running while sendData waits)" to { _ -> false },
        "TcpBridge zeroWindowKillMs 300 s" to { p -> p > 300_000 },
        "Tunnel.IDLE_MS (OFF/blind path)" to { p -> p >= Tunnel.IDLE_MS }
    )
    private val originSilent: Map<String, (Long) -> Boolean> = mapOf(
        "ORIGIN_READ_TIMEOUT_MS" to { p -> p >= ORIGIN_READ_TIMEOUT_MS }
    )

    private fun fires(m: Map<String, (Long) -> Boolean>, p: Long) = m.filter { it.value(p) }.keys

    @Test fun noTimerInTheCodeFitsTheRigClientStall() {
        assertEquals(emptySet<String>(), fires(clientStall, 30_000L))
        assertEquals("no timer of the code fires at 35 s: the closer is not one of these constants", emptySet<String>(), fires(clientStall, 35_000L))
        assertEquals(emptySet<String>(), fires(clientStall, 45_000L))
    }

    @Test fun originSilenceWouldFireAt35sButIsNotTheRigScenario() {
        assertEquals(emptySet<String>(), fires(originSilent, 25_000L))
        assertEquals(setOf("ORIGIN_READ_TIMEOUT_MS"), fires(originSilent, 35_000L))
    }

    @Test fun theRigThresholdIsInsideTheOriginTimeoutWindowButTheScenarioDiffers() {
        assertTrue(ORIGIN_READ_TIMEOUT_MS in 30_000..35_000)
    }

    /**
     * The match (APK 1.38, commit c236eee3): TcpBridge.sendData counted 200 per wait wake-up and set the flow dead (no RST, no log) when the count passed 30_000.
     * Every ACK-flagged packet wakes the wait, so wall time is a little under the count. The window shuts a moment after the client stops reading.
     * Model: the flow dies when 151 wake-ups of 200 ms are counted; wakes come at least every 200 ms.
     */
    private fun v138Killed(pauseMs: Long, windowShutAfterMs: Long): Boolean = pauseMs - windowShutAfterMs > 30_000

    @Test fun apk138SilentThirtySecondCounterFitsTheRigThreshold() {
        /* the window closes within about 1 s of the client stopping (kernel and bridge buffers are full by then) */
        assertFalse(v138Killed(30_000, 0)); assertFalse(v138Killed(31_000, 1_000))   /* T12g: 31 s passes */
        assertTrue(v138Killed(32_000, 0)); assertTrue(v138Killed(35_000, 1_000)); assertTrue(v138Killed(45_000, 1_000))   /* 32 s and up fail */
    }

    /** Current code: a wall-clock limit of 5 minutes, not a count of wake-ups, and the flow is reset with an RST. */
    @Test fun currentSendDataUsesWallClockFiveMinutes() {
        val src = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")
        assertFalse(src.contains("waited+=200"))
        assertFalse(src.contains("waited>30_000"))
        assertTrue(src.contains("zeroWindowKillMs=300_000"))
        assertTrue(src.contains("(System.nanoTime()-stallStart)/1_000_000>zeroWindowKillMs") || src.contains("ZeroWindow.expired(stallStart,System.nanoTime(),zeroWindowKillMs"))
    }
}
