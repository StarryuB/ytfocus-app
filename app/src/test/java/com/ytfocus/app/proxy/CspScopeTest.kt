package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* CSP is only stripped for a document we inject into; every other response keeps its policy. */
class CspScopeTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val h = listOf("Content-Type: application/javascript", "Content-Security-Policy: default-src 'self'", "Content-Security-Policy-Report-Only: default-src 'self'")

    @Test fun keptWhenNothingIsInjected() {
        val out = Http1.clientResponseHeaders(h, stripCsp = false)
        assertTrue(out.any { it.startsWith("Content-Security-Policy:") })
        assertTrue(out.any { it.startsWith("Content-Security-Policy-Report-Only:") })
    }
    @Test fun strippedWhenWeInject() {
        val out = Http1.clientResponseHeaders(h, stripCsp = true)
        assertFalse(out.any { it.startsWith("Content-Security-Policy", true) })
    }
    @Test fun altSvcIsAlwaysCleared() {
        assertTrue(Http1.clientResponseHeaders(listOf("Alt-Svc: h3=\":443\""), stripCsp = false).contains("Alt-Svc: clear"))
    }
    @Test fun onlyHtmlDocumentsCountAsInjectable() {
        assertTrue(Http1.isInjectableType("text/html; charset=utf-8"))
        assertFalse(Http1.isInjectableType("application/javascript"))
        assertFalse(Http1.isInjectableType(null))
    }
}
