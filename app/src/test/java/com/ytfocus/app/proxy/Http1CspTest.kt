package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* YouTube document answers carry CSP with script-src 'nonce-...' 'strict-dynamic': an inline <script>
   we inject has no nonce, so if the header reached the client our payload would be blocked. The proxy
   must strip CSP and CSP-Report-Only from every response. Header shapes below match real m.youtube.com
   document answers. */
class Http1CspTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()

    @Test fun contentSecurityPolicyIsStripped() {
        val out = Http1.clientResponseHeaders(listOf(
            "Content-Type: text/html; charset=utf-8",
            "Content-Security-Policy: script-src 'nonce-Abc123Nonce' 'strict-dynamic' 'unsafe-eval' https://www.youtube.com https://s.ytimg.com; object-src 'none'; base-uri 'none'; frame-ancestors 'none'",
            "Content-Security-Policy-Report-Only: default-src 'self'; report-uri https://csp.withyoutube.com/cspreport",
            "content-security-policy: script-src 'nonce-LowerCase'",
            "Content-Length: 5"))
        assertEquals(listOf("Content-Type: text/html; charset=utf-8", "Alt-Svc: clear"), out)
    }

    /* A page whose CSP arrives only as a <meta http-equiv> tag would still block us: the fixtures carry
       none, but the invariant worth pinning is that the payload is inline-only (no external src/href),
       so stripping the header is sufficient. */
    @Test fun injectedPayloadIsInlineOnly() {
        val css = java.io.File("src/main/assets/injection.css").readText()
        val js = java.io.File("src/main/assets/injection.js").readText()
        assertFalse(css.contains("http://") || css.contains("https://"))
        assertFalse(js.contains("src=") || js.contains("import("))
    }
}
