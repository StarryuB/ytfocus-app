package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Lane echwatch-fp, FN-1. Rig run chromelane43 (build 1.38, Cromite 153, Chrome Secure DNS to a local DoH server that
 * answered HTTPS(65) for m.youtube.com with a fake ECH config): Chrome sent 7 ClientHellos with the ECH extension
 * (0xfe0d), outer SNI public.ech-test.invalid, to 192.178.183.139 (the YouTube address from the DoH A answer); 0 YouTube SNIs
 * were seen, and the relay saw 0 DNS queries. Under DoH the YouTube IP set is learned only from plain YouTube SNI, so a
 * real ECH flow goes to an address the set does not know, and EchWatch (dstIsYtIp required) cannot count it.
 * Wanted: an ECH hello with a non-YouTube outer SNI to an address that is neither a known YouTube nor a known non-YouTube
 * address is counted in a separate EchWatch.unknownCount (observe only). The strict count stays for known YouTube IPs.
 * RED: EchWatch.unknownCount does not exist yet. NOT RUN (no gradle on Y).
 */
class EchWatchUnknownIpTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun r() = EchWatch.reset()
    @After fun after() = EchWatch.reset()

    @Test fun echToUnknownAddressIsCountedSeparately() {
        assertFalse(EchWatch.observe(true, "public.ech-test.invalid", dstIsYtIp = false, dstKnownOther = false))
        assertEquals(0, EchWatch.count)
        assertEquals(1, EchWatch.unknownCount)
    }

    @Test fun knownOtherAddressIsNotUnknown() {
        EchWatch.observe(true, "www.google.com", dstIsYtIp = false, dstKnownOther = true)
        assertEquals(0, EchWatch.unknownCount)
    }

    @Test fun noEchIsNeverCounted() {
        EchWatch.observe(false, "public.ech-test.invalid", dstIsYtIp = false, dstKnownOther = false)
        assertEquals(0, EchWatch.unknownCount)
    }

    @Test fun youtubeOuterNameIsNeverUnknown() {
        EchWatch.observe(true, "m.youtube.com", dstIsYtIp = false, dstKnownOther = false)
        assertEquals(0, EchWatch.unknownCount)
    }

    @Test fun resetClearsUnknownCount() {
        EchWatch.observe(true, "x.example", dstIsYtIp = false, dstKnownOther = false)
        EchWatch.reset()
        assertEquals(0, EchWatch.unknownCount)
    }
}
