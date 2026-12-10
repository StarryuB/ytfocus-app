package com.ytfocus.app.vpn

import com.ytfocus.app.proxy.CLIENT_HEAD_READ_MS
import com.ytfocus.app.proxy.HEAD_TOTAL_MS
import com.ytfocus.app.proxy.MITM_HANDSHAKE_MS
import com.ytfocus.app.proxy.MITM_IDLE_MS
import com.ytfocus.app.proxy.ORIGIN_CONNECT_TIMEOUT_MS
import com.ytfocus.app.proxy.ORIGIN_HANDSHAKE_MS
import com.ytfocus.app.proxy.ORIGIN_READ_TIMEOUT_MS
import com.ytfocus.app.proxy.PLAIN_READ_TIMEOUT_MS
import com.ytfocus.app.proxy.PLAIN_WRITE_STALL_MS
import com.ytfocus.app.proxy.Tunnel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scans every timeout constant and pins the ordering the docs promise: no outer
 *  layer may cut a connection before the inner layer it carries (docs/TIMEOUTS.md). */
class TimeoutConsistencyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun `timeout values`() {
        assertEquals(15_000, ORIGIN_CONNECT_TIMEOUT_MS)      // TCP connect to an origin
        assertEquals(30_000, ORIGIN_READ_TIMEOUT_MS)         // one read from an origin
        assertEquals(15_000L, HEAD_TOTAL_MS)                 // whole client request-head budget
        assertEquals(30_000, CLIENT_HEAD_READ_MS)            // one read while the head arrives
        assertEquals(15_000, MITM_HANDSHAKE_MS)              // TLS handshake with the client
        assertEquals(120_000, MITM_IDLE_MS)                  // idle keep-alive on a MITM connection
        assertEquals(30_000, PLAIN_READ_TIMEOUT_MS)          // one read on the plain no-MITM relay
        assertEquals(30_000L, PLAIN_WRITE_STALL_MS)          // a write of the plain answer to a client that stopped reading
        assertEquals(15_000L, ORIGIN_HANDSHAKE_MS)           // whole TLS handshake with an origin
        assertEquals(300_000, Tunnel.IDLE_MS)                // idle blind tunnel
        assertEquals(30_000L, YtVpnService.UDP_IDLE_MS)      // idle UDP flow in UdpNat
        assertEquals(60_000L, Watchdog.INTERVAL_MS)          // watchdog tick when down or in lockdown
        assertEquals(300_000L, WatchdogInterval.RUNNING_MS)  // watchdog tick when the service is healthy
        assertEquals(20_000L, BOOT_RESTART_MS)               // boot-time service restart delay
        assertEquals(600_000L, WatchdogBackoff.MAX_MS)       // watchdog back-off cap
    }

    @Test fun `watchdog backoff progression`() {
        assertEquals(60_000L, WatchdogBackoff.delayMs(1))
        assertEquals(120_000L, WatchdogBackoff.delayMs(2))
        assertEquals(240_000L, WatchdogBackoff.delayMs(3))
        assertEquals(480_000L, WatchdogBackoff.delayMs(4))
        assertEquals(600_000L, WatchdogBackoff.delayMs(5))   // capped
        assertEquals(600_000L, WatchdogBackoff.delayMs(100))
        assertEquals(60_000L, WatchdogBackoff.delayMs(100, lockdown = true)) // lockdown never backs off
    }

    @Test fun `no outer timeout cuts an inner stage early`() {
        // Head: the total budget, not the per-read cap, is what ends a slow head.
        assertTrue(HEAD_TOTAL_MS <= CLIENT_HEAD_READ_MS)
        // Handshake fits inside one head read.
        assertTrue(MITM_HANDSHAKE_MS <= CLIENT_HEAD_READ_MS)
        // A connect is a subset of a read's patience.
        assertTrue(ORIGIN_CONNECT_TIMEOUT_MS <= ORIGIN_READ_TIMEOUT_MS)
        // The plain relay is exactly as patient with slow origins as the MITM path.
        assertEquals(ORIGIN_READ_TIMEOUT_MS, PLAIN_READ_TIMEOUT_MS)
        // The plain relay ends a stalled write with the same patience as a stalled read.
        assertEquals(ORIGIN_READ_TIMEOUT_MS.toLong(), PLAIN_WRITE_STALL_MS)
        // The origin handshake is a subset of one origin read's patience.
        assertTrue(ORIGIN_HANDSHAKE_MS <= ORIGIN_READ_TIMEOUT_MS)
        // A slow origin answer is ended by the read timeout, never by the keep-alive guard.
        assertTrue(MITM_IDLE_MS > ORIGIN_READ_TIMEOUT_MS)
        // Blind tunnels (video, long streams) outlive the MITM keep-alive guard.
        assertTrue(Tunnel.IDLE_MS > MITM_IDLE_MS)
        // The boot restart fires before the first watchdog tick would.
        assertTrue(BOOT_RESTART_MS < Watchdog.INTERVAL_MS)
        // A down service is checked at least as fast as a healthy one.
        assertTrue(Watchdog.INTERVAL_MS <= WatchdogInterval.RUNNING_MS)
        // Back-off never drops below the base tick.
        assertTrue(Watchdog.INTERVAL_MS <= WatchdogBackoff.MAX_MS)
    }
}
