package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Test

class ParseAuthorityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun hostPort() = assertEquals(Pair("m.youtube.com", 443), parseAuthority("m.youtube.com:443"))
    @Test fun hostOnlyDefaults443() = assertEquals(Pair("youtube.com", 443), parseAuthority("youtube.com"))
    @Test fun customPort() = assertEquals(Pair("example.com", 8443), parseAuthority("example.com:8443"))
    @Test fun badPortIsRefused() = assertEquals(Pair("", 443), parseAuthority("example.com:abc"))
    @Test fun outOfRangePortIsRefused() {
        for (a in listOf("example.com:99999", "example.com:0", "example.com:65536", "example.com:-1", "example.com:+80", "example.com:80:80", "[::1]:abc", "[::1]x", "example.com:\u0664\u0664\u0663", "example.com:0000000443"))
            assertEquals(a, Pair("", 443), parseAuthority(a))
    }
    @Test fun emptyPortMeansDefault() { assertEquals(Pair("example.com", 443), parseAuthority("example.com:")); assertEquals(Pair("::1", 443), parseAuthority("[::1]:")) }
    @Test fun portBounds() { assertEquals(Pair("a.com", 1), parseAuthority("a.com:1")); assertEquals(Pair("a.com", 65535), parseAuthority("a.com:65535")) }
    @Test fun ipv6Literal() = assertEquals(Pair("2001:db8::1", 8443), parseAuthority("[2001:db8::1]:8443"))
    @Test fun ipv6NoPort() = assertEquals(Pair("2001:db8::1", 443), parseAuthority("[2001:db8::1]"))
    @Test fun malformedIpv6() = assertEquals(Pair("", 443), parseAuthority("[2001:db8::1"))
    @Test fun empty() = assertEquals(Pair("", 443), parseAuthority(""))
}
