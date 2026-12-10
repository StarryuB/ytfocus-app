package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class ProxyAuthTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun req(extra: String) = "CONNECT a.youtube.com:443 HTTP/1.1\r\nHost: a.youtube.com:443\r\n$extra\r\n"
    @Test fun rightTokenPasses() = assertTrue(ProxyAuth.ok(req("X-YTF-Auth: abc\r\n"), "abc"))
    @Test fun lowerCaseHeaderPasses() = assertTrue(ProxyAuth.ok(req("x-ytf-auth: abc\r\n"), "abc"))
    @Test fun wrongTokenFails() = assertFalse(ProxyAuth.ok(req("X-YTF-Auth: abd\r\n"), "abc"))
    @Test fun missingHeaderFails() = assertFalse(ProxyAuth.ok(req(""), "abc"))
    @Test fun prefixOfTokenFails() = assertFalse(ProxyAuth.ok(req("X-YTF-Auth: ab\r\n"), "abc"))
    @Test fun tokenIsRandomHex() { assertEquals(48, ProxyAuth.token.length); assertTrue(ProxyAuth.token.all { it in "0123456789abcdef" }) }
}
