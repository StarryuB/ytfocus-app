package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/**
 * The plain-HTTP fallback connected to the first Host line and forwarded the request with every Host line (or an
 * absolute-URI naming another host) unchanged: the origin could answer the other authority's content over this
 * connection. Two conflicting authorities are now refused (closed); an absolute-URI without a Host line supplies the
 * target itself. NOT COMPILED, NOT RUN by the author; on the old code plainTarget does not exist, so this does not compile there.
 */
class PlainTargetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun aSingleHostLineGivesTheTarget() {
        assertEquals("example.com" to 80, plainTarget("GET / HTTP/1.1", listOf("Host: example.com")))
        assertEquals("example.com" to 8080, plainTarget("GET / HTTP/1.1", listOf("host: example.com:8080")))
    }
    @Test fun anAbsoluteUriAndHostThatAgreeAreFine() {
        assertEquals("example.com" to 80, plainTarget("GET http://example.com/x HTTP/1.1", listOf("Host: example.com")))
        assertEquals("example.com" to 80, plainTarget("GET http://example.com:80/x HTTP/1.1", listOf("Host: example.com")))
    }
    @Test fun anAbsoluteUriWithoutAHostLineSuppliesTheTarget() {
        assertEquals("example.com" to 8080, plainTarget("GET http://example.com:8080/x?y=1 HTTP/1.1", emptyList()))
    }
    @Test fun twoHostLinesThatDisagreeAreRefused() {
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: a.com", "Host: b.com")))
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: a.com", "Host: a.com:8080")))
    }
    @Test fun twoHostLinesThatAgreeAreFine() {
        assertEquals("a.com" to 80, plainTarget("GET / HTTP/1.1", listOf("Host: a.com", "Host: a.com")))
    }
    @Test fun anAbsoluteUriThatNamesAnotherHostIsRefused() {
        assertNull(plainTarget("GET http://b.com/x HTTP/1.1", listOf("Host: a.com")))
    }
    @Test fun noAuthorityAtAllIsRefused() {
        assertNull(plainTarget("GET / HTTP/1.1", emptyList()))
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: ")))
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: a.com:abc")))
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: a.com:0")))
        assertNull(plainTarget("GET / HTTP/1.1", listOf("Host: a.com:99999")))
    }
    @Test fun anIpv6AuthorityKeepsItsBrackets() {
        assertEquals("::1" to 8080, plainTarget("GET / HTTP/1.1", listOf("Host: [::1]:8080")))
        assertEquals("::1" to 80, plainTarget("GET http://[::1]/x HTTP/1.1", emptyList()))
    }
}
