package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane/ytf-thread5: a blocked UDP packet to a YouTube address renews its entry, at most once a minute per address, without adding entries.
   NOT COMPILED, NOT RUN. By reading the code the first two tests fail on thread4 (no renew: the entry expires 24 h after learn). */
class YtIpRenewTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private val y = ip(142, 250, 4, 91)
    private val h = 3_600_000L; private val min = 60_000L

    @Test fun aBlockedQuicPacketKeepsTheAddressPast24h() {
        val s = YtIpSet(); s.learn(y, 0)
        var t = 0L
        repeat(30) { t += h; assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, t)) }   /* a QUIC attempt every hour for 30 h */
        assertTrue("still in the set at 30 h, 30 h after learn", s.contains(y, t + 23 * h))
    }
    @Test fun withoutTrafficTheAddressStillExpiresAt24h() {
        val s = YtIpSet(); s.learn(y, 0); UdpPolicy.classify(y, 443, s, 10 * min)
        assertTrue(s.contains(y, 10 * min + 24 * h - 1)); assertFalse(s.contains(y, 10 * min + 24 * h + 1))
    }
    @Test fun renewalIsRateLimitedToOncePerMinute() {
        val s = YtIpSet(); s.learn(y, 0)
        s.renew(y, 90_000)                                   /* expiry 24 h + 90 s */
        s.renew(y, 120_000)                                  /* 30 s later: ignored */
        assertTrue(s.contains(y, 24 * h + 89_000))           /* contains() removes an expired entry, so the "gone after 90 s" check comes last */
        s.renew(y, 150_000)                                  /* 60 s after the last renewal: accepted */
        assertTrue(s.contains(y, 24 * h + 149_000))
        assertFalse(s.contains(y, 24 * h + 151_000))
    }
    @Test fun renewNeverAddsAnUnknownAddressOrRevivesAnExpiredOne() {
        val s = YtIpSet(); s.renew(y, 0); assertEquals(0, s.size)
        s.learn(y, 0); s.renew(y, 25 * h); assertFalse(s.contains(y, 25 * h)); assertEquals(0, s.size)
    }
    @Test fun forwardedPacketsToOtherSitesDoNotRenewAYoutubeEntry() {
        val o = ip(203, 0, 113, 7); val s = YtIpSet(); s.learn(y, 0); s.learnOther(o, 0)
        UdpPolicy.classify(o, 443, s, 10 * min)
        assertFalse(s.contains(y, 24 * h + 1))
    }
    @Test fun renewalCapsAtTheFloorAndNeverShortensALongerEntry() {
        val s = YtIpSet(ttlCapMs = 48 * h, ttlFloorMs = 24 * h); s.learn(y, 0, ttlSec = 40 * 3600L)   /* 40 h entry */
        s.renew(y, 10 * min)                                 /* now + 24 h < 40 h: unchanged */
        assertTrue(s.contains(y, 40 * h - 1))
    }
}
