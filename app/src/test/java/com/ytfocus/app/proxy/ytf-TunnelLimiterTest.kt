package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class TunnelLimiterTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun refusesBeyondTheCap() {
        val l = TunnelLimiter(2)
        assertTrue(l.tryAcquire()); assertTrue(l.tryAcquire())
        assertFalse(l.tryAcquire())
        assertEquals(2, l.active)
    }
    @Test fun releaseFreesASlot() {
        val l = TunnelLimiter(1)
        assertTrue(l.tryAcquire()); l.release(); assertTrue(l.tryAcquire())
    }
    @Test fun releaseNeverGoesNegative() {
        val l = TunnelLimiter(1); l.release(); l.release()
        assertEquals(0, l.active)
        assertTrue(l.tryAcquire()); assertFalse(l.tryAcquire())
    }
}
