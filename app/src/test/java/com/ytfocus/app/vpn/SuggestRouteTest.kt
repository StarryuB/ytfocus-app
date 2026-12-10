package com.ytfocus.app.vpn

import com.ytfocus.app.inject.FilterConfig
import org.junit.Assert.*
import org.junit.Test

/**
 * lane suggest-vpn-route. NOT COMPILED, NOT RUN (gradle gate). Guard tests, no product change.
 * Facts (rig-a resolver, 2026-12-07): suggestqueries-clients6.youtube.com resolves to shared Google addresses (getent: 142.251.167.100/.101,
 * python getaddrinfo: 172.253.63.100-102,113,138,139; the answer differs per resolver). TCP routing therefore must NOT depend on the IP:
 * TcpBridge routes a flow by its ClientHello SNI (FlowRoute.of(sni, FilterConfig.isTarget(sni))), and YtIpSet (QUIC only) learns by the DNS question NAME.
 */
class SuggestRouteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val host = "suggestqueries-clients6.youtube.com"
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private fun nameBytes(n: String): ByteArray { val o = java.io.ByteArrayOutputStream(); for (l in n.split('.')) { o.write(l.length); o.write(l.toByteArray()) }; o.write(0); return o.toByteArray() }
    private fun query(n: String) = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + nameBytes(n) + byteArrayOf(0, 1, 0, 1)
    private fun reply(n: String, ips: List<IntArray>, ttl: Int = 300): ByteArray {
        var b = byteArrayOf(0x12, 0x34, 0x81.toByte(), 0x80.toByte(), 0, 1, 0, ips.size.toByte(), 0, 0, 0, 0) + nameBytes(n) + byteArrayOf(0, 1, 0, 1)
        for (a in ips) b += byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, (ttl shr 24).toByte(), (ttl shr 16).toByte(), (ttl shr 8).toByte(), ttl.toByte(), 0, 4, a[0].toByte(), a[1].toByte(), a[2].toByte(), a[3].toByte())
        return b
    }

    @Test fun nameIsYoutubeAndMitmTarget() {
        assertTrue(YtIpSet.isYtName(host)); assertTrue(FilterConfig.isTarget(host))
        assertEquals(FlowRoute.PROXY, FlowRoute.of(host, FilterConfig.isTarget(host)))
    }
    @Test fun lookalikesAreNotRouted() {
        for (h in listOf("suggestqueries.google.com", "suggestqueries-clients6.youtube.com.evil.org", "suggestqueries-clients6youtube.com", "clients6.google.com")) {
            assertFalse(h, FilterConfig.isTarget(h)); assertEquals(FlowRoute.DIRECT, FlowRoute.of(h, FilterConfig.isTarget(h)))
        }
    }
    @Test fun quicToTheObservedAddressesFallsBackToTcp() {
        val s = YtIpSet(); val ips = listOf(intArrayOf(142, 251, 167, 100), intArrayOf(142, 251, 167, 101), intArrayOf(172, 253, 63, 100), intArrayOf(172, 253, 63, 138))
        s.learnFromDns(query(host), reply(host, ips), 1000)
        for (a in ips) assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(a[0], a[1], a[2], a[3]), 443, s, 2000))
    }
    /* a shared Google address learned first for a NON-YouTube name stays learnable as YouTube: the YouTube entry wins in classify */
    @Test fun sharedAddressLearnedAsYoutubeWinsOverOther() {
        val s = YtIpSet(); val a = intArrayOf(142, 251, 167, 101)
        s.learnFromDns(query("www.google.com"), reply("www.google.com", listOf(a)), 0)
        s.learnFromDns(query(host), reply(host, listOf(a)), 10)
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(a[0], a[1], a[2], a[3]), 443, s, 20))
    }
    @Test fun googleSuggestHostIsNotYoutubeAndQuicForwardsAfterResolve() {
        val s = YtIpSet(); val a = intArrayOf(142, 250, 217, 142)
        s.learnFromDns(query("suggestqueries.google.com"), reply("suggestqueries.google.com", listOf(a)), 0)
        assertEquals(0, s.size)
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(a[0], a[1], a[2], a[3]), 443, s, 1000))
    }
}
