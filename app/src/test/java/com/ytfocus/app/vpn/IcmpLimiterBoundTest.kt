package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** coverage-next-5: IcmpLimiter.removeEldestEntry bounds the table through allow(), plus the per-key gap. */
class IcmpLimiterBoundTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun key(port: Int): UdpNat.Key = UdpNat.Key(port, 0x08080808, 53)

    @Test fun removeEldestEntry_dropsTheOldestPastMaxKeys() {
        val l = IcmpLimiter(minGapMs = 200, maxKeys = 2)
        assertTrue(l.allow(key(1), 0))
        assertTrue(l.allow(key(2), 0))
        assertEquals(2, l.size)
        assertTrue(l.allow(key(3), 0)) // key(1) is dropped
        assertEquals(2, l.size)
        assertTrue(l.allow(key(1), 100)) // forgotten: allowed at once, and now key(2) is the one dropped
        assertEquals(2, l.size)
        assertFalse(l.allow(key(3), 100)) // key(3) was stamped at 0: 100 < 200 refuses, proving it survived
    }

    @Test fun allow_oneUnreachablePerKeyPerGap() {
        val l = IcmpLimiter(minGapMs = 200, maxKeys = 8)
        assertTrue(l.allow(key(1), 0))
        assertFalse(l.allow(key(1), 100))
        assertTrue(l.allow(key(1), 200)) // the gap ends exactly at minGapMs
        assertTrue(l.allow(key(2), 100)) // the gap is per key
    }
}
