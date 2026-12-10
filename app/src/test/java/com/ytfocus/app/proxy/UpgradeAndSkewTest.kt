package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class UpgradeAndSkewTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    @Test fun websocketUpgradeDetected() {
        assertTrue(Http1.isUpgrade(listOf("Host: x", "Upgrade: websocket", "Connection: Upgrade")))
        assertTrue(Http1.isUpgrade(listOf("connection: keep-alive, Upgrade")))
        assertTrue(Http1.isUpgrade(listOf("UPGRADE: h2c")))
    }
    @Test fun normalRequestNotUpgrade() {
        assertFalse(Http1.isUpgrade(listOf("Host: x", "Connection: keep-alive", "Accept: */*")))
    }
    @Test fun response501WellFormed() {
        val s = String(Http1.NOT_IMPLEMENTED, Charsets.US_ASCII)
        assertTrue(s.startsWith("HTTP/1.1 501 "))
        assertTrue(s.endsWith("\r\n\r\n"))
        assertTrue(s.contains("Content-Length: 0"))
    }
    @Test fun certBackdatedOneDay() {
        assertEquals(1_000_000_000L - 86_400_000L, certNotBefore(1_000_000_000L))
        // phone clock 23h behind still sees the cert as valid
        assertTrue(certNotBefore(2_000_000_000L) <= 2_000_000_000L - 23L * 3600 * 1000)
    }
}
