package com.ytfocus.app.vpn

import com.ytfocus.app.inject.InjectEvidence
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Lane doh-visible. The DoH block stays, but the user must be able to see it work: refused TCP/443 SYNs to a DoH
 * resolver are counted (observe only, like EchWatch) and shown on the Status page. Plus edge cases of the relay answer.
 * RED: DohBlock.observeSyn/refusedCount/reset, Snapshot.dohBlocked and the new names do not exist yet. NOT RUN (no gradle on Y).
 */
class DohVisibleTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Before fun clean() { DohBlock.reset() }
    @After fun cleanAfter() { DohBlock.reset() }   /* test-reliability2: the refused-SYN counter is process-wide; later classes in the same JVM must not see this one's count */

    private fun q(name: String, type: Int = 1, flagsHi: Int = 0x01, qd: Int = 1, ar: Int = 0, edns: Boolean = false): ByteArray {
        val n = java.io.ByteArrayOutputStream()
        for (l in name.split('.')) { n.write(l.length); n.write(l.toByteArray()) }
        n.write(0)
        var b = byteArrayOf(0x12, 0x34, flagsHi.toByte(), 0, 0, qd.toByte(), 0, 0, 0, 0, 0, (if (edns) 1 else ar).toByte()) + n.toByteArray() +
            byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
        if (edns) b += byteArrayOf(0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0)   // root name, OPT, udp 4096, no rdata
        return b
    }
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d

    // (a) count
    @Test fun refusedSynIsCountedOnce() {
        assertEquals(0, DohBlock.refusedCount)
        assertTrue(DohBlock.observeSyn(ip(8, 8, 8, 8), 443))
        assertEquals(1, DohBlock.refusedCount)
        assertTrue(DohBlock.observeSyn(ip(1, 1, 1, 1), 443))
        assertEquals(2, DohBlock.refusedCount)
    }
    @Test fun otherSynIsNotCountedNorRefused() {
        assertFalse(DohBlock.observeSyn(ip(8, 8, 8, 8), 853))
        assertFalse(DohBlock.observeSyn(ip(142, 250, 1, 1), 443))
        assertEquals(0, DohBlock.refusedCount)
    }
    @Test fun snapshotCarriesTheCountAndResetClearsIt() {
        DohBlock.observeSyn(ip(9, 9, 9, 9), 443)
        assertEquals(1, InjectEvidence.tracker.snapshot(0L).dohBlocked)
        InjectEvidence.tracker.reset()
        assertEquals(0, InjectEvidence.tracker.snapshot(0L).dohBlocked)
    }
    @Test fun noteIsShownOnlyWhenRunningAndCountAbove0() {
        assertFalse(InjectEvidence.Note.DOH_BLOCKED in InjectEvidence.notes(true, InjectEvidence.Snapshot(0, 0, 0, false)))
        assertTrue(InjectEvidence.Note.DOH_BLOCKED in InjectEvidence.notes(true, InjectEvidence.Snapshot(0, 0, 0, false, dohBlocked = 2)))
        assertFalse(InjectEvidence.Note.DOH_BLOCKED in InjectEvidence.notes(false, InjectEvidence.Snapshot(0, 0, 0, false, dohBlocked = 2)))
    }

    // (c) relay answer edge cases
    @Test fun mixedCaseNameIsBlocked() {
        val r = DnsUtil.nxdomainFor(q("dNs.GoOgLe")) { null }
        assertNotNull(r); assertEquals(3, r!![3].toInt() and 0x0F)
    }
    @Test fun strictHostIsExemptEvenInMixedCase() {
        assertNull(DnsUtil.nxdomainFor(q("dns.google")) { "dns.google" })
        assertNull(DnsUtil.nxdomainFor(q("DNS.Google")) { "dns.google." })
    }
    @Test fun twoQuestionsAndRepliesAreIgnored() {
        assertNull(DnsUtil.nxdomainFor(q("dns.google", qd = 2)) { null })
        assertNull(DnsUtil.nxdomainFor(q("dns.google", flagsHi = 0x81)) { null })
    }
    @Test fun ednsQueryGetsAReplyWithZeroCountsAndCutAfterTheQuestion() {
        val query = q("dns.google", edns = true)
        val r = DnsUtil.nxdomainFor(query) { null }!!
        for (k in 6..11) assertEquals("count byte $k", 0, r[k].toInt())
        assertEquals(DnsUtil.questionEnd(query), r.size)
        assertEquals(1, DnsUtil.u16(r, 4))
    }
    @Test fun httpsTypeForADohNameHasNoAnswer() {
        val r = DnsUtil.nxdomainFor(q("dns.google", 65)) { null }!!
        assertEquals(0, DnsUtil.u16(r, 6)); assertTrue("QR set", (r[2].toInt() and 0x80) != 0)
    }
    @Test fun rdIsCopiedFromTheQuery() {
        val on = DnsUtil.nxdomainFor(q("dns.google", flagsHi = 0x01)) { null }!!
        val off = DnsUtil.nxdomainFor(q("dns.google", flagsHi = 0x00)) { null }!!
        assertEquals(1, on[2].toInt() and 1); assertEquals("RD=0 query gets RD=0", 0, off[2].toInt() and 1)
        assertEquals("RA stays set", 0x80, off[3].toInt() and 0x80)
    }

    // (d) more names
    @Test fun moreDohNamesAreBlocked() {
        for (n in listOf("dns.google.com", "dns64.dns.google", "one.one.one.one", "1dot1dot1dot1.cloudflare-dns.com",
            "dns10.quad9.net", "dns11.quad9.net", "doh.cleanbrowsing.org", "dns.sb", "dns.mullvad.net", "dns0.eu"))
            assertNotNull(n, DnsUtil.nxdomainFor(q(n)) { null })
    }
    @Test fun lookalikesPass() {
        for (n in listOf("dns.sb.example.com", "xdns.sb", "dns0.eu.evil.org", "mydns.google", "one.one.one.one.net"))
            assertNull(n, DnsUtil.nxdomainFor(q(n)) { null })
    }
}
