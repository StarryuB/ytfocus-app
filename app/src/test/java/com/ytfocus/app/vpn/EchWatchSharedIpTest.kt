package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * Lane echwatch-fp. Chrome sends a GREASE ECH extension (0xfe0d, random payload) in ClientHellos to servers that
 * publish no ECH config. A Google front-end IP serves YouTube and other Google names, so a hello with outer SNI
 * www.google.com and an ECH extension to an IP in the YouTube set is counted as a "hidden YouTube flow" (false positive),
 * although the same IP was also resolved for a non-YouTube name through the relay (YtIpSet.knownOther).
 * Wanted: EchWatch.observe(hasEch, outerSni, dstIsYtIp, dstKnownOther) does not count when the IP is also a known
 * non-YouTube address. Counts when it is YouTube-only (the real hole).
 * RED: the 4-argument observe does not exist yet. NOT RUN (no gradle on Y).
 */
class EchWatchSharedIpTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun r() = EchWatch.reset()

    @Test fun sharedGoogleIpIsNotCounted() {
        assertFalse(EchWatch.observe(true, "www.google.com", dstIsYtIp = true, dstKnownOther = true))
        assertEquals(0, EchWatch.count)
    }

    @Test fun youtubeOnlyIpIsCounted() {
        assertTrue(EchWatch.observe(true, "public.example", dstIsYtIp = true, dstKnownOther = false))
        assertEquals(1, EchWatch.count)
    }

    @Test fun nullOuterSniOnSharedIpIsNotCounted() {
        assertFalse(EchWatch.observe(true, null, dstIsYtIp = true, dstKnownOther = true))
    }

    @Test fun youtubeNameNeverCounted() {
        assertFalse(EchWatch.observe(true, "m.youtube.com", dstIsYtIp = true, dstKnownOther = false))
    }
}
