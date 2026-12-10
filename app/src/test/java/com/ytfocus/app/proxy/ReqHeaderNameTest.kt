package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/* lane/proxy-http-fuzz-oracle. RFC 9112 5.1: a request field line is "token ':' value"; whitespace between the name and the colon must be rejected with 400.
   The relay frames the request from the headers it parses by exact name ("transfer-encoding:", "content-length:"), then forwards every other line verbatim and adds its own
   Content-Length. A line such as "Transfer-Encoding : chunked" matched none of that, was forwarded as it came, and an origin that trims the name would read the body as
   chunked while we framed it by length: request smuggling on a keep-alive connection. Oracle written from the RFC token rule, fixed seed, cases from FuzzSize. NOT COMPILED, NOT RUN. */
class ReqHeaderNameTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val tchar = "!#$%&'*+-.^_`|~"
    private fun isTchar(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in tchar

    /** RFC oracle: the text before the first colon is a non-empty token. */
    private fun ref(line: String): Boolean { val i = line.indexOf(':'); return i > 0 && line.substring(0, i).all { isTchar(it) } }

    private val src: String by lazy { File("src/main/java/com/ytfocus/app/proxy/Http1.kt").readText() }

    @Test fun theNamedAttackLinesAreRefused() {
        for (l in listOf("Transfer-Encoding : chunked", "Transfer-Encoding\t: chunked", "Content-Length : 5", " Transfer-Encoding: chunked", "Transfer-Encoding", "X-A b: c", ": value", "Na\u00e9me: v", "A@B: c", "A(B): c", "A\"B: c", "A/B: c"))
            assertFalse("must refuse: $l", Http1.validRequestHeaderLine(l))
    }

    @Test fun ordinaryBrowserLinesStayAccepted() {
        for (l in listOf("Host: www.youtube.com", "User-Agent: Mozilla/5.0 (Linux; Android 14)", "Accept-Language: vi,en;q=0.8", "x-goog-visitor-id: abc=", "Cookie: a=b; c=d", "Sec-Fetch-Mode: navigate", "Referer:", "X_Custom.Name~1: v", "Origin: null", "If-None-Match: W/\"abc\""))
            assertTrue("must accept: $l", Http1.validRequestHeaderLine(l))
    }

    @Test fun seededDifferentialAgainstTheTokenRule() {
        val r = Random(seed)
        val pool = "abcXYZ019-_.!#$%&'*+^`|~ \t:;@()\"/<>?[]{}\\,=\u00e9\u0000\r"
        var accepted = 0; var refused = 0
        repeat(cases) { i ->
            val name = StringBuilder(); repeat(r.nextInt(14)) { name.append(if (r.nextInt(3) == 0) pool[r.nextInt(pool.length)] else "abcdefghijklmnopqrstuvwxyz-"[r.nextInt(27)]) }
            val line = when (r.nextInt(5)) { 0 -> name.toString() ; 1 -> "$name: v"; 2 -> "$name : v"; 3 -> "$name:v:w"; else -> "$name:" }
            val want = ref(line)
            assertEquals("case $i line=${line.map { if (it.code < 32 || it.code > 126) "\\u%04x".format(it.code) else it.toString() }.joinToString("")}", want, Http1.validRequestHeaderLine(line))
            if (want) accepted++ else refused++
        }
        assertTrue("both branches reached ($accepted/$refused)", accepted > cases / 20 && refused > cases / 20)
    }

    @Test fun theRelayAnswers400BeforeItLooksAtAnyOtherHeader() {
        val a = src.indexOf("val reqHeaders = try { readHeaders(clientIn")
        assertTrue(a > 0)
        val after = src.substring(a)
        val v = after.indexOf("validRequestHeaderLine(")
        val up = after.indexOf("isUpgrade(reqHeaders)")
        assertTrue("validRequestHeaderLine must run right after the head is read", v in 0 until up)
        assertTrue(after.substring(v, up).contains("badRequest(clientOut)"))
    }
}
