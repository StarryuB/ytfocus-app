package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/** The plain-HTTP fallback forwards the request to an arbitrary origin: the per-process proxy token and proxy credentials must stay behind. */
class PlainHeadersTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun proxyTokenAndCredentialsAreNotForwarded() {
        val out = plainForwardHeaders(listOf(
            "Host: example.com", "X-YTF-Auth: 0123abcd", "x-ytf-auth: zzz", "Proxy-Authorization: Basic eDp5",
            "Proxy-Connection: keep-alive", "Connection: keep-alive", "User-Agent: u", "Accept: */*"))
        assertEquals(listOf("Host: example.com", "User-Agent: u", "Accept: */*"), out)
    }

    @Test fun similarNamesAreKept() {
        val out = plainForwardHeaders(listOf("X-Connection-Id: 1", "X-YTF-Authx: 1"))
        assertEquals(listOf("X-Connection-Id: 1", "X-YTF-Authx: 1"), out)
    }
}
