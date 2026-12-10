package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class EchWatchTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun r() = EchWatch.reset()

    private fun hello(sni: String, ech: Boolean): ByteArray {
        fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
        val name = sni.toByteArray()
        val sniExt = u16(0) + u16(name.size + 5) + u16(name.size + 3) + byteArrayOf(0) + u16(name.size) + name
        val echExt = if (ech) u16(0xfe0d) + u16(4) + byteArrayOf(0, 0, 0, 0) else ByteArray(0)
        val exts = sniExt + echExt
        val body = u16(0x0303) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + u16(exts.size) + exts
        return byteArrayOf(1, 0, (body.size shr 8).toByte(), body.size.toByte()) + body
    }

    @Test fun detectsEchExtension() {
        assertTrue(TcpUtil.hasEch(hello("cloudflare-ech.com", true)))
        assertFalse(TcpUtil.hasEch(hello("m.youtube.com", false)))
    }

    @Test fun countsOnlyNonYoutubeOuterSniToYoutubeIp() {
        assertTrue(EchWatch.observe(true, "cloudflare-ech.com", true))
        assertEquals(1, EchWatch.count); assertEquals("cloudflare-ech.com", EchWatch.lastOuterSni)
        assertFalse(EchWatch.observe(true, "m.youtube.com", true))   // plain youtube name: bridge already routes it
        assertFalse(EchWatch.observe(false, "example.com", true))    // no ech
        assertFalse(EchWatch.observe(true, "example.com", false))    // not a YouTube IP
        assertEquals(1, EchWatch.count)
    }

    @Test fun nullOuterSniWithEchToYoutubeIpIsCounted() {
        assertTrue(EchWatch.observe(true, null, true)); assertEquals(1, EchWatch.count)
    }
}
