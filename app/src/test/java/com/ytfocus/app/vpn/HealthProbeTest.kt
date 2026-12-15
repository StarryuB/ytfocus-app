package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* A run that is up and dead at the same time: isRunning says true while the tun fd, the proxy thread or the
   loop behind them is gone. The watchdog only sees a dead process and a thread's own recovery only fires when
   the thread ends, so the invariants are checked from inside the run. */
class HealthProbeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun v(running: Boolean = true, tunUp: Boolean = true, fd: Boolean = true, alive: Boolean = true, stopped: Boolean = false, since: Long? = null, now: Long = 1_000_000L) =
        HealthProbe.verdict(running = running, tunUp = tunUp, fdValid = fd, proxyAlive = alive, proxyStopped = stopped, mismatchSinceMs = since, nowMs = now)

    @Test fun aHealthyRunIsLeftAlone() {
        assertEquals(HealthProbe.Verdict.OK, v())
    }

    /* Nothing running is the watchdog's case, never this check's: a rebuild asked for here would fight the
       user's Stop and the teardown already under way. */
    @Test fun aStoppedRunIsNotThisChecksBusiness() {
        assertEquals(HealthProbe.Verdict.OK, v(running = false, tunUp = false, fd = false, alive = false, stopped = true))
        assertEquals(HealthProbe.Verdict.OK, v(running = false, tunUp = false))
    }

    @Test fun aClosedTunDescriptorIsARebuild() {
        assertEquals(HealthProbe.Verdict.REBUILD, v(fd = false))
    }

    @Test fun aDeadOrStoppedProxyIsARebuild() {
        assertEquals(HealthProbe.Verdict.REBUILD, v(alive = false))
        assertEquals(HealthProbe.Verdict.REBUILD, v(stopped = true))
    }

    /* isRunning turns true before the tun thread flips tunUp: a start is not a fault for the first half minute. */
    @Test fun aStartInsideTheGraceWindowIsNotAFault() {
        assertEquals(HealthProbe.Verdict.OK, v(tunUp = false, since = 1_000_000L - 5_000L))
        assertEquals(HealthProbe.Verdict.OK, v(tunUp = false, since = 1_000_000L - HealthProbe.MISMATCH_GRACE_MS + 1))
    }

    @Test fun aFlagThatStaysUpWithoutItsLoopIsARebuild() {
        assertEquals(HealthProbe.Verdict.REBUILD, v(tunUp = false, since = 1_000_000L - HealthProbe.MISMATCH_GRACE_MS))
        assertEquals(HealthProbe.Verdict.REBUILD, v(tunUp = false, since = 1L))
    }

    /* The caller resets the marker as soon as the two agree again, so a slow start does not leave a stale age behind. */
    @Test fun theGraceIsHalfAMinute() {
        assertEquals(30_000L, HealthProbe.MISMATCH_GRACE_MS)
    }

    /* Idle is healthy: an hour without a packet must not restart the filter, and no input of this check is a
       traffic counter (the loop flag is set for as long as the loop reads). */
    @Test fun idleTimeIsNotAnInput() {
        assertEquals(HealthProbe.Verdict.OK, v(tunUp = true, since = null, now = 3_600_000L))
    }
}
