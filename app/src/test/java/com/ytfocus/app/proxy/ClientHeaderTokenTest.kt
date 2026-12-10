package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientHeaderTokenTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    @Test fun lineWithoutColonIsDropped() {
        val out = Http1.clientResponseHeaders(listOf("Content-Type: text/html", "garbage line", "X-A: 1"))
        assertFalse(out.contains("garbage line"))
        assertTrue(out.contains("Content-Type: text/html")); assertTrue(out.contains("X-A: 1"))
    }
    @Test fun nameWithSpaceOrControlOrHighByteIsDropped() {
        val bad = listOf("Bad Name: v", " Lead: v", "Tab\tName: v", "Na\u00e9me: v", ": empty", "Na(me: v", "Na\"me: v", "Na/me: v")
        val out = Http1.clientResponseHeaders(bad + "Good-Name_1: ok")
        for (b in bad) assertFalse(b, out.contains(b))
        assertTrue(out.contains("Good-Name_1: ok"))
    }
    @Test fun allRfc7230TcharsAreKept() {
        val n = "!#\$%&'*+-.^_`|~09azAZ"
        assertTrue(Http1.clientResponseHeaders(listOf("$n: v")).contains("$n: v"))
    }
    @Test fun alwaysEndsWithAltSvcClear() {
        assertEquals("Alt-Svc: clear", Http1.clientResponseHeaders(listOf("nocolon")).last())
    }
}
