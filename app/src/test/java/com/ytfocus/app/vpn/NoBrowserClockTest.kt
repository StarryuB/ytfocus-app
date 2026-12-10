package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/** The no-browser miss count (one per MIN_GAP_MS at most) uses the wall clock and stores the time of the last counted miss. A clock set back (manual change, a network time fix) leaves that time in the future: nothing counts until the clock catches up, so the count freezes below the disarm limit and the watchdog restarts the service every minute. A clock that went back is still not COUNTED (Critic15VpnTest); the stored time moves to the new clock instead. Read from the code, NOT COMPILED, NOT RUN. */
class NoBrowserClockTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun aClockThatWentBackIsNotCountedButMovesTheAnchor() {
        assertEquals(1, NoBrowserCount.next(1, 10_000_000L, 5_000_000L))
        assertTrue(NoBrowserCount.shouldStore(1, 1, 10_000_000L, 5_000_000L))
    }
    @Test fun theNextMissAFullGapAfterTheNewAnchorCounts() {
        assertEquals(2, NoBrowserCount.next(1, 5_000_000L, 5_000_000L + NoBrowserCount.MIN_GAP_MS))
    }
    @Test fun aMissInsideTheGapStoresNothing() {
        assertFalse(NoBrowserCount.shouldStore(1, 1, 1_000L, 2_000L))
        assertFalse(NoBrowserCount.shouldStore(1, 1, 1_000L, 1_000L))
    }
    @Test fun aCountedMissIsStoredAndTheFirstOneToo() {
        assertTrue(NoBrowserCount.shouldStore(1, 2, 1_000L, 1_000L + NoBrowserCount.MIN_GAP_MS))
        assertTrue(NoBrowserCount.shouldStore(0, 1, 0L, 5L))
    }
}
