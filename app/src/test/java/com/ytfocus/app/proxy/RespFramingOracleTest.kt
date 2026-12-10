package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.util.Random

/* lane/resp-header-smuggle. Origin -> browser side, RFC 9112 6.3 / 5.1 / 9110 8.6 written as an oracle, not copied from the code.
   Rules: Content-Length is 1*DIGIT (OWS around list items is SP or HTAB only); a list or repeated lines must all be equal; anything else is an unrecoverable framing error
   (the connection is closed, never reused). A field name with whitespace before the colon (or a folded first line) is not recognised as Transfer-Encoding or
   Content-Length by the relay, but a lenient origin frames its answer by it: keep-alive reuse then desyncs the pooled connection (response queue poisoning).
   Response splitting: readAsciiLine ends at LF and drops CR, so a value cannot carry a line break; pinned below by a source-level test of the writer.
   Seed fixed, cases from FuzzSize. NOT COMPILED, NOT RUN. */
class RespFramingOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val src: String by lazy { File("src/main/java/com/ytfocus/app/proxy/Http1.kt").readText() }

    /** RFC oracle. null = no Content-Length line, Long = the one agreed value, "ERR" = framing error. */
    private fun ref(headers: List<String>): Any? {
        val vals = headers.filter { it.regionMatches(0, "content-length:", 0, 15, true) }.flatMap { it.substring(15).split(',') }.map { it.trim(' ', '\t') }
        if (vals.isEmpty()) return null
        var agreed: BigInteger? = null
        for (v in vals) {
            if (v.isEmpty() || !v.all { it in '0'..'9' }) return "ERR"
            val n = BigInteger(v)
            if (n > BigInteger.valueOf(Long.MAX_VALUE)) return "ERR"
            if (agreed != null && agreed != n) return "ERR"
            agreed = n
        }
        return agreed!!.toLong()
    }
    private fun got(headers: List<String>): Any? = try { Http1.responseContentLength(headers) } catch (e: IOException) { "ERR" }

    @Test fun theNamedValuesFromTheReview() {
        for (v in listOf("+5", "0x5", "5a", "-5", "", " ", "5 5", "1e3", "99999999999999999999", "9223372036854775808", "\u00a05", "5\u00a0", "\u000b5", "\u00855", "5,", ",5", "5,6", "5, 6"))
            assertEquals("Content-Length: [$v]", "ERR", got(listOf("Content-Length: $v")))
        assertEquals("two lines", "ERR", got(listOf("Content-Length: 5", "content-length: 6")))
        for (v in listOf("5", " 5", "5 ", "\t5\t", "005", "0", "9223372036854775807", "5, 5", "5,5"))
            assertEquals("Content-Length: [$v]", ref(listOf("Content-Length: $v")), got(listOf("Content-Length: $v")))
        assertEquals(5L, got(listOf("Content-Length: 5", "CONTENT-LENGTH: 5")))
        assertNull(got(listOf("Content-Type: text/html")))
    }

    @Test fun seededContentLengthDifferential() {
        val r = Random(seed)
        val atoms = listOf("0", "1", "5", "7", "42", "007", "+5", "-5", "0x5", "5a", "", " ", "\t", "\u00a0", "\u0085", "\u000b", "9223372036854775807", "9223372036854775808", "123456789012345678901", "1,2", "5,5", ",", ";", "e3", "5 5", "५")
        var ok = 0; var err = 0; var none = 0
        repeat(cases) { i ->
            val lines = mutableListOf<String>()
            repeat(r.nextInt(4)) {
                val v = StringBuilder(); repeat(1 + r.nextInt(3)) { v.append(atoms[r.nextInt(atoms.size)]) }
                val name = listOf("Content-Length", "content-length", "CONTENT-LENGTH", "X-Content-Length", "Content-Length-X", "Content-Type")[r.nextInt(6)]
                lines.add("$name:${if (r.nextBoolean()) " " else ""}$v")
            }
            val want = ref(lines)
            assertEquals("case $i headers=${lines.map { l -> l.map { if (it.code < 32 || it.code > 126) "\\u%04x".format(it.code) else it.toString() }.joinToString("") }}", want, got(lines))
            when (want) { null -> none++; "ERR" -> err++; else -> ok++ }
        }
        assertTrue("all three branches reached (ok=$ok err=$err none=$none)", ok > cases / 50 && err > cases / 50 && none > cases / 50)
    }

    @Test fun whitespaceBeforeTheColonOnFramingNamesIsAmbiguous() {
        for (l in listOf("Transfer-Encoding : chunked", "Content-Length : 5", "Content-Length\t: 5", "transfer-encoding  :chunked", " Content-Length: 5", "\tTransfer-Encoding: chunked"))
            assertTrue("ambiguous: [$l]", Http1.responseFramingNameAmbiguous(listOf("Server: x", l)))
        for (l in listOf("Transfer-Encoding: chunked", "Content-Length: 5", "X-Content-Length : 5", "Content-Type : text/html", "Cache-Control: no-cache", "Content-Length-X: 5"))
            assertFalse("clean: [$l]", Http1.responseFramingNameAmbiguous(listOf(l)))
    }

    @Test fun seededNameDifferential() {
        val r = Random(seed + 1)
        val ws = listOf("", " ", "\t", "  ")
        val names = listOf("Content-Length", "content-length", "Transfer-Encoding", "TRANSFER-ENCODING", "Content-Type", "X-Transfer-Encoding", "Content-Lengthx", "Server")
        repeat(cases) { i ->
            val pre = ws[r.nextInt(4)]; val post = ws[r.nextInt(4)]; val n = names[r.nextInt(names.size)]
            val line = "$pre$n$post: v"
            val want = (pre.isNotEmpty() || post.isNotEmpty()) && n.lowercase() in setOf("content-length", "transfer-encoding")
            assertEquals("case $i [$line]", want, Http1.responseFramingNameAmbiguous(listOf(line)))
        }
    }

    @Test fun relayUsesBothChecksBeforeFraming() {
        val a = src.indexOf("val respHeaders = readHeaders(srvIn, MAX_RESP_HEADERS")
        assertTrue(a > 0)
        val after = src.substring(a)
        val body = after.indexOf("val src0")
        val seam = after.indexOf("responseFraming(method, statusCode, respHeaders, origin10)")
        assertTrue("framing seam (runs both checks on respHeaders) missing or late", seam in 0 until body)
        assertTrue("ambiguity check inside the seam", "if (responseFramingNameAmbiguous(h)) throw" in src)
        assertTrue("strict Content-Length inside the seam", "responseContentLength(h)" in src)
        assertFalse("the lenient parse is gone", after.substring(0, body).contains("toLongOrNull()   /* Transfer-Encoding wins"))
    }

    @Test fun clientResponseHeadersCannotCarryALineBreakOrAFramingName() {
        val h = listOf("Content-Type: text/html", "X-A: b\r\nSet-Cookie: x=1", "Content-Length: 5", "Transfer-Encoding: chunked", "Content-Security-Policy: default-src 'none'", "Bad Name: v", "Content-Length : 9")
        val out = Http1.clientResponseHeaders(h)
        for (l in out) assertFalse("no CR/LF inside a forwarded line: [$l]", l.contains('\r') || l.contains('\n') || l.startsWith("Set-Cookie"))
        assertFalse(out.any { it.startsWith("Content-Length", true) || it.startsWith("Transfer-Encoding", true) || it.startsWith("Content-Security", true) || it.startsWith("Bad") })
    }
}
