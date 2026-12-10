package com.ytfocus.app.vpn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** coverage-next-4 (vpn part): YtIpSet.touchOther renews a known non-YouTube address from the touch time and
    ignores an unknown one. */
class Next4VpnGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun touchOther_renewsFromTheTouchTime() {
        val s = YtIpSet(otherTtlMs = 300_000)
        s.learnOther(0x08080808, 1_000) // known until 301_000
        assertTrue(s.knownOther(0x08080808, 1_000))
        s.touchOther(0x08080808, 200_000) // now known until 500_000, not 301_000
        assertTrue(s.knownOther(0x08080808, 350_000)) // would be expired without the touch
        assertFalse(s.knownOther(0x08080808, 500_000)) // exp <= now is out
    }

    @Test fun touchOther_unknownAddressStaysUnknown() {
        val s = YtIpSet(otherTtlMs = 300_000)
        s.touchOther(0x08080808, 1_000)
        assertFalse(s.knownOther(0x08080808, 1_000))
        assertFalse(s.knownOther(0x08080808, 2_000))
    }
}
