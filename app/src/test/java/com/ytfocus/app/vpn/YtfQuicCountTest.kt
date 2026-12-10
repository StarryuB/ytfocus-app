package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class YtfQuicCountTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private val yt = ip(142, 250, 80, 46)
    private fun set() = YtIpSet().also { it.learn(yt, 0) }

    @Test fun quicToAYoutubeAddressCounts() = assertTrue(UdpPolicy.isYoutubeQuic(yt, 443, set(), 1_000))
    @Test fun multicastMdnsAndSsdpDoNotCount() {
        val s = set()
        assertFalse(UdpPolicy.isYoutubeQuic(ip(224, 0, 0, 251), 5353, s, 1_000))
        assertFalse(UdpPolicy.isYoutubeQuic(ip(239, 255, 255, 250), 1900, s, 1_000))
    }
    @Test fun quicToAnAddressWeNeverSawResolvedDoesNotCount() = assertFalse(UdpPolicy.isYoutubeQuic(ip(8, 8, 8, 8), 443, set(), 1_000))
    @Test fun otherUdpPortsToYoutubeDoNotCount() = assertFalse(UdpPolicy.isYoutubeQuic(yt, 3478, set(), 1_000))
}
