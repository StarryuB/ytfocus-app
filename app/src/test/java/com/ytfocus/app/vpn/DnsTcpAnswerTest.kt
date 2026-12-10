package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * Lane doh-block-r9. The DNS-over-TCP path in TcpBridge.dnsFlow answers one framed query in this order: HTTPS/SVCB
 * NODATA, NXDOMAIN for a well-known DoH host name (strict Private DNS host exempt), the upstream resolver, SERVFAIL.
 * The order lives in the pure function DnsTcpAnswer.answer so it can be tested without the bridge harness.
 * RED: DnsTcpAnswer does not exist yet. NOT RUN (no gradle on Y).
 */
class DnsTcpAnswerTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun q(name: String, type: Int = 1): ByteArray {
        val n = java.io.ByteArrayOutputStream()
        for (l in name.split('.')) { n.write(l.length); n.write(l.toByteArray()) }
        n.write(0)
        return byteArrayOf(0x12, 0x34, 0x01, 0, 0, 1, 0, 0, 0, 0, 0, 0) + n.toByteArray() +
            byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    }
    private fun rcode(r: ByteArray) = r[3].toInt() and 0x0F
    private val upstream = byteArrayOf(9, 9, 9)

    @Test fun dohNameIsNxdomainAndNeverReachesTheResolver() {
        var asked = 0
        val r = DnsTcpAnswer.answer(q("dns.google"), { null }) { asked++; upstream }!!
        assertEquals(3, rcode(r)); assertEquals(0, asked)
    }

    @Test fun httpsRecordIsNodataEvenForAnOrdinaryName() {
        var asked = 0
        val r = DnsTcpAnswer.answer(q("www.example.org", 65), { null }) { asked++; upstream }!!
        assertEquals(0, rcode(r)); assertEquals(0, DnsUtil.u16(r, 6)); assertEquals(0, asked)
    }

    @Test fun strictPrivateDnsHostGoesToTheResolver() {
        val r = DnsTcpAnswer.answer(q("dns.google"), { "dns.google" }) { upstream }
        assertArrayEquals(upstream, r)
    }

    @Test fun ordinaryNameGoesToTheResolver() {
        assertArrayEquals(upstream, DnsTcpAnswer.answer(q("www.youtube.com"), { null }) { upstream })
    }

    @Test fun resolverFailureGivesServfail() {
        val a = DnsTcpAnswer.answer(q("www.example.org"), { null }) { null }!!
        assertEquals(2, rcode(a))
        val b = DnsTcpAnswer.answer(q("www.example.org"), { null }) { throw RuntimeException("boom") }!!
        assertEquals(2, rcode(b))
    }

    @Test fun noResolverGivesServfail() {
        assertEquals(2, rcode(DnsTcpAnswer.answer(q("www.example.org"), { null }, null)!!))
    }

    @Test fun garbageGivesNullOrServfailNotACrash() {
        val r = DnsTcpAnswer.answer(ByteArray(5), { null }) { upstream }
        assertTrue(r == null || r.contentEquals(upstream) || rcode(r) == 2)   /* upstream is 3 bytes: rcode(r) reads r[3], so it must not run first */
    }
}
