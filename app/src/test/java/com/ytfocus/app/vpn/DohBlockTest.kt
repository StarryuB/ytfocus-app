package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * Lane doh-block. Chrome Secure DNS in "automatic" mode upgrades to DoH when the system DNS server is a known provider
 * (the VPN advertises 8.8.8.8) and falls back to the system DNS when the DoH server cannot be reached. Rig measurement
 * (chromelane31/34/43): with DoH the relay sees no DNS, the YouTube IP set stays empty and an HTTPS RR with ECH keys
 * reaches Chrome. Wanted: while the filter runs, the DNS relay answers NXDOMAIN for the well-known DoH host names
 * (so the browser falls back to the relay), except the host name the user set as strict Private DNS; and the TCP
 * bridge refuses TCP 443 to the well-known DoH addresses with an RST.
 * RED: DnsUtil.nxdomainFor and DohBlock do not exist yet. NOT RUN (no gradle on Y). Not verified on a device.
 */
class DohBlockTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun q(name: String, type: Int = 1, qr: Boolean = false): ByteArray {
        val n = java.io.ByteArrayOutputStream()
        for (l in name.split('.')) { n.write(l.length); n.write(l.toByteArray()) }
        n.write(0)
        val flags = if (qr) 0x81 else 0x01
        return byteArrayOf(0x12, 0x34, flags.toByte(), 0, 0, 1, 0, 0, 0, 0, 0, 0) + n.toByteArray() +
            byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    }
    private val names = listOf("dns.google", "chrome.cloudflare-dns.com", "cloudflare-dns.com", "mozilla.cloudflare-dns.com",
        "dns.quad9.net", "doh.opendns.com", "dns.nextdns.io", "dns.adguard-dns.com")

    @Test fun dohNamesGetNxdomainForAnyType() {
        for (n in names) for (t in listOf(1, 28, 65)) {
            val query = q(n, t)
            val r = DnsUtil.nxdomainFor(query) { null }
            assertNotNull("$n type $t", r)
            assertEquals("txid kept", 0x12, r!![0].toInt() and 0xFF); assertEquals(0x34, r[1].toInt() and 0xFF)
            assertEquals("QR+RD+RA", 0x81, r[2].toInt() and 0xFF)
            assertEquals("rcode 3", 0x83, r[3].toInt() and 0xFF)
            assertEquals("QDCOUNT 1", 1, DnsUtil.u16(r, 4))
            for (k in 6..11) assertEquals(0, r[k].toInt())
            assertEquals("cut after the question", DnsUtil.questionEnd(query), r.size)
        }
    }

    @Test fun otherNamesPassThrough() {
        for (n in listOf("www.youtube.com", "www.google.com", "dns.google.evil.org", "notdns.google", "example.org", "google"))
            assertNull(n, DnsUtil.nxdomainFor(q(n)) { null })
    }

    @Test fun strictPrivateDnsHostIsExempt() {
        assertNull(DnsUtil.nxdomainFor(q("dns.google")) { "dns.google" })
        assertNotNull("another DoH name is still blocked", DnsUtil.nxdomainFor(q("cloudflare-dns.com")) { "dns.google" })
    }

    @Test fun repliesAndMultiQuestionAreIgnored() {
        assertNull(DnsUtil.nxdomainFor(q("dns.google", 1, qr = true)) { null })
        val m = q("dns.google"); m[5] = 2; assertNull(DnsUtil.nxdomainFor(m) { null })
        assertNull(DnsUtil.nxdomainFor(ByteArray(10)) { null })
    }

    @Test fun lookupOfAllowIsLazy() {
        var asked = 0
        DnsUtil.nxdomainFor(q("www.youtube.com")) { asked++; null }
        assertEquals("the setting is read only for a DoH name", 0, asked)
    }

    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d

    @Test fun wellKnownDohAddressesAreRefusedOnTcp443() {
        for (a in listOf(ip(8,8,8,8), ip(8,8,4,4), ip(1,1,1,1), ip(1,0,0,1), ip(9,9,9,9), ip(149,112,112,112), ip(208,67,222,222), ip(208,67,220,220)))
            assertTrue(DohBlock.refuseTcp(a, 443))
    }

    @Test fun otherAddressesAndPortsAreNotRefused() {
        assertFalse(DohBlock.refuseTcp(ip(8,8,8,8), 53))
        assertFalse(DohBlock.refuseTcp(ip(8,8,8,8), 853))
        assertFalse(DohBlock.refuseTcp(ip(142,250,1,1), 443))
        assertFalse(DohBlock.refuseTcp(ip(1,1,1,2), 443))
    }

    /* lane dns-doh-more. RED: these names and addresses are not in DohBlock yet. NOT RUN. */
    private val moreNames = listOf("8888.google", "security.cloudflare-dns.com", "family.cloudflare-dns.com", "dns9.quad9.net", "dns12.quad9.net",
        "freedns.controld.com", "dns.controld.com", "doh.libredns.gr", "doh.applied-privacy.net", "unfiltered.adguard-dns.com", "family.adguard-dns.com",
        "doh.dns.sb", "doh.familyshield.opendns.com", "unfiltered.joindns4.eu", "protective.joindns4.eu", "dns.alidns.com")

    @Test fun moreDohNamesGetNxdomain() {
        for (n in moreNames) assertNotNull(n, DnsUtil.nxdomainFor(q(n)) { null })
        assertNull("the web sites stay open", DnsUtil.nxdomainFor(q("controld.com")) { null })
        assertNull(DnsUtil.nxdomainFor(q("www.libredns.gr")) { null })
        assertNull(DnsUtil.nxdomainFor(q("adguard-dns.io")) { null })
        assertEquals("18 earlier names + 16 new ones", 34, DohBlock.NAMES.size)
    }

    @Test fun moreQuad9AddressesAreRefused() {
        for (d in 10..12) assertTrue(DohBlock.refuseTcp(ip(9, 9, 9, d), 443))
        assertFalse(DohBlock.refuseTcp(ip(9, 9, 9, 13), 443))
        assertFalse(DohBlock.refuseTcp(ip(9, 9, 9, 11), 80))
    }
}
