package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class YtIpSetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private fun nameBytes(n: String): ByteArray {
        val o = java.io.ByteArrayOutputStream()
        for (l in n.split('.')) { o.write(l.length); o.write(l.toByteArray()) }
        o.write(0); return o.toByteArray()
    }
    private fun query(n: String) = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + nameBytes(n) + byteArrayOf(0, 1, 0, 1)
    /* reply with a CNAME (pointer to the question name) then A records */
    private fun reply(n: String, ips: List<IntArray>, ttl: Int = 120): ByteArray {
        var b = byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, (ips.size + 1).toByte(), 0, 0, 0, 0) + nameBytes(n) + byteArrayOf(0, 1, 0, 1)
        val cn = nameBytes("l.google.com")
        b += byteArrayOf(0xC0.toByte(), 12, 0, 5, 0, 1, 0, 0, 0, 60, 0, cn.size.toByte()) + cn
        for (a in ips) b += byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, (ttl shr 24).toByte(), (ttl shr 16).toByte(), (ttl shr 8).toByte(), ttl.toByte(), 0, 4,
            a[0].toByte(), a[1].toByte(), a[2].toByte(), a[3].toByte())
        return b
    }

    @Test fun ytNames() {
        for (n in listOf("youtube.com", "www.youtube.com", "M.YouTube.com.", "rr1---sn-x.googlevideo.com", "i.ytimg.com", "yt3.ggpht.com", "www.youtube-nocookie.com"))
            assertTrue(n, YtIpSet.isYtName(n))
        for (n in listOf("google.com", "notyoutube.com", "youtube.com.evil.org", "ytimg.com.cn", ""))
            assertFalse(n, YtIpSet.isYtName(n))
    }
    @Test fun learnsARecordsBehindCname() {
        val s = YtIpSet()
        s.learnFromDns(query("www.youtube.com"), reply("www.youtube.com", listOf(intArrayOf(142, 250, 4, 91), intArrayOf(142, 250, 4, 93))), 1000)
        assertTrue(s.contains(ip(142, 250, 4, 91), 2000)); assertTrue(s.contains(ip(142, 250, 4, 93), 2000))
        assertFalse(s.contains(ip(142, 250, 4, 92), 2000))
    }
    @Test fun otherSitesNotLearned() {
        val s = YtIpSet()
        s.learnFromDns(query("www.google.com"), reply("www.google.com", listOf(intArrayOf(142, 250, 4, 99))), 0)
        assertEquals(0, s.size)
        assertTrue(s.knownOther(ip(142, 250, 4, 99), 1))
    }
    /* red before: an expired YouTube entry (60-300s) let QUIC to YouTube through and the page skipped the filter */
    @Test fun youtubeIpStaysBlockedLong() {
        val s = YtIpSet(); val y = ip(142, 250, 4, 91)
        s.learn(y, 0)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, 3_600_000))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(y, 443, s, 7 * 3_600_000L)) // even after expiry: never seen as another site
    }
    @Test fun quicToUnknownAddressIsBlocked() {
        val s = YtIpSet()
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(172, 217, 1, 1), 443, s, 1))
        s.learnFromDns(query("www.example.com"), reply("www.example.com", listOf(intArrayOf(172, 217, 1, 1))), 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(172, 217, 1, 1), 443, s, 1000))
    }
    @Test fun garbageRepliesDoNotThrow() {
        val s = YtIpSet(); val q = query("www.youtube.com")
        val r = reply("www.youtube.com", listOf(intArrayOf(1, 2, 3, 4)))
        for (cut in 0..r.size) s.learnFromDns(q, r.copyOf(cut), 0)
        val rnd = java.util.Random(1)
        repeat(500) { val m = r.copyOf(); m[rnd.nextInt(m.size)] = rnd.nextInt().toByte(); s.learnFromDns(q, m, 0) }
        s.learnFromDns(ByteArray(3), r, 0)
    }
    @Test fun ttlIsClampedShortAndExpires() {
        val s = YtIpSet(ttlCapMs = 300_000, ttlFloorMs = 60_000)
        s.learn(5, 0, ttlSec = 86_400); assertTrue(s.contains(5, 299_999)); assertFalse(s.contains(5, 300_001))
        s.learn(6, 0, ttlSec = 1); assertTrue(s.contains(6, 59_999)); assertFalse(s.contains(6, 60_001))
    }
    @Test fun setIsBounded() {
        val s = YtIpSet(maxEntries = 100)
        for (i in 1..10_000) s.learn(i, 0)
        assertEquals(100, s.size); assertTrue(s.contains(10_000, 1)); assertFalse(s.contains(1, 1))
    }
    @Test fun sniLearning() {
        val s = YtIpSet(); s.learnFromSni("www.youtube.com", 77, 0); s.learnFromSni("example.com", 78, 0)
        assertTrue(s.contains(77, 1)); assertFalse(s.contains(78, 1))
    }
    @Test fun classification() {
        val s = YtIpSet(ttlCapMs = 300_000, ttlFloorMs = 60_000); s.learn(ip(142, 250, 4, 91), 0)
        s.learnOther(ip(172, 217, 1, 1), 0)
        s.learnOther(ip(142, 250, 4, 91), 0)
        assertEquals(UdpAction.DNS, UdpPolicy.classify(ip(8, 8, 8, 8), 53, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(142, 250, 4, 91), 443, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(142, 250, 4, 91), 443, s, 400_000)) // expired: no longer YouTube-known, not other-known either
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(172, 217, 1, 1), 443, s, 1)) // google.com QUIC keeps UDP
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(1, 2, 3, 4), 3478, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(224, 0, 0, 251), 5353, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(255, 255, 255, 255), 67, s, 1))
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(127, 0, 0, 1), 9, s, 1))
    }

    /* An address shared by a Google site and a YouTube name: whichever order the relay saw them in, UDP/443 to it
       must stay blocked once the YouTube name is known (youtube.com hosts on shared Google frontends). */
    @Test fun sharedIpOtherFirstThenYoutubeDnsIsBlocked() {
        val s = YtIpSet(); val shared = ip(142, 251, 1, 1)
        s.learnFromDns(query("accounts.google.com"), reply("accounts.google.com", listOf(intArrayOf(142, 251, 1, 1))), 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(shared, 443, s, 1000))
        s.learnFromDns(query("studio.youtube.com"), reply("studio.youtube.com", listOf(intArrayOf(142, 251, 1, 1))), 2000)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, s, 3000))
        s.learnFromDns(query("accounts.google.com"), reply("accounts.google.com", listOf(intArrayOf(142, 251, 1, 1))), 4000) // refresh of the other entry
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, s, 5000))
    }
    @Test fun sharedIpOtherFirstThenYoutubeSniIsBlocked() {
        val s = YtIpSet(); val shared = ip(142, 251, 1, 2)
        s.learnOther(shared, 0)
        s.learnFromSni("studio.youtube.com", shared, 10)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, s, 20))
    }
    /* Known gap (documents current behaviour, measured nowhere on a device): a YouTube name whose DNS bypassed the
       relay (DoH / Private DNS) on an IP that is in `others` is forwarded until the first TCP ClientHello teaches it. */
    @Test fun sharedIpWithYoutubeDnsBypassedIsForwardedUntilSni() {
        val s = YtIpSet(); val shared = ip(142, 251, 1, 3)
        s.learnOther(shared, 0)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(shared, 443, s, 10))
        s.learnFromSni("www.youtube.com", shared, 20)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(shared, 443, s, 30))
    }
}
