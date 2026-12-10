package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* The bridge and tun are IPv4 only. An AAAA answer for a YouTube name lets the browser connect over IPv6, outside the VPN, unfiltered. */
class DnsAaaaYtTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun q(name: String, type: Int): ByteArray {
        val n = java.io.ByteArrayOutputStream()
        for (l in name.split('.')) { n.write(l.length); n.write(l.toByteArray()) }
        n.write(0)
        return byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + n.toByteArray() + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    }
    @Test fun aaaaForYouTubeNamesGetsNodata() {
        for (n in listOf("www.youtube.com", "m.youtube.com", "rr1---sn-x.googlevideo.com", "i.ytimg.com", "youtu.be")) {
            val r = DnsUtil.nodataFor(q(n, 28))
            assertNotNull(n, r)
            assertEquals(0x81, r!![2].toInt() and 0xFF); assertEquals(0x80, r[3].toInt() and 0xFF)
            for (k in 6..11) assertEquals(0, r[k].toInt())
        }
    }
    @Test fun aaaaForOtherNamesPassesThrough() {
        for (n in listOf("www.google.com", "notyoutube.com", "youtube.com.evil.org", "example.org")) assertNull(n, DnsUtil.nodataFor(q(n, 28)))
    }
    @Test fun aForYouTubeStillPassesThrough() { assertNull(DnsUtil.nodataFor(q("www.youtube.com", 1))) }
    @Test fun httpsStillFilteredForAnyName() { assertNotNull(DnsUtil.nodataFor(q("example.org", 65))) }
}
