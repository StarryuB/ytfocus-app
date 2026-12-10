package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/ytf-thread4: a YouTube address stays in the YT set for at least 24 h after it was last seen, and UDP/443 to it is always ICMP, whatever learnOther says.
   NOT COMPILED, NOT RUN. With the old 6 h floor, quicToYoutubeIpAfter7hWithLearnOtherIsStillBlocked fails by reading the code (entry expired, knownOther true -> FORWARD); no run happened. */
class YtIpSet24hTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private val y = ip(142, 250, 4, 91)
    private val h = 3_600_000L

    @Test fun quicToYoutubeIpAfter7hWithLearnOtherIsStillBlocked() {
        val s = YtIpSet(); s.learn(y, 0)
        s.learnOther(y, 7 * h)                       /* the browser resolved a non-YouTube name to the same address */
        assertTrue(s.contains(y, 7 * h))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, 7 * h))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, 23 * h))
    }
    @Test fun shortDnsTtlStillGivesAtLeast24h() {
        val s = YtIpSet(); s.learn(y, 0, ttlSec = 60)
        assertTrue(s.contains(y, 24 * h - 1))
    }
    @Test fun afterMoreThan24hUnseenTheAddressIsReleased() {
        val s = YtIpSet(); s.learn(y, 0)
        assertFalse(s.contains(y, 24 * h + 1))
        assertEquals("unknown address: still blocked", UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, 24 * h + 1))
        s.learnOther(y, 24 * h + 1)                  /* seen resolved for another site only now */
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(y, 443, s, 24 * h + 2))
    }
    @Test fun seeingTheAddressAgainRestartsTheWindow() {
        val s = YtIpSet(); s.learn(y, 0); s.learn(y, 20 * h)
        assertTrue(s.contains(y, 43 * h)); assertFalse(s.contains(y, 44 * h + 1))
    }
    @Test fun otherAddressesAreNotAffected() {
        val o = ip(203, 0, 113, 7); val s = YtIpSet(); s.learnOther(o, 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(o, 443, s, 60_000))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(o, 443, s, 6 * 60_000L))
    }
}
