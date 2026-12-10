package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * RFC 9110 8.6 / 9112 6.3 model for the request Content-Length: a list of 1*DIGIT values, OWS (SP / HTAB only) around each,
 * every value equal. Anything else is a framing error. The response side (responseContentLength) already trims only SP and
 * HTAB; the request side used String.trim(), which also removes NBSP, the C0 separators 0x1C-0x1F and other Unicode spaces,
 * so "Content-Length: <NBSP>5" was a valid length on the request side and an error on the response side.
 */
class Http1HeaderModelTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = 0x4EAD_E121L

    private fun nameCase(r: Random) = listOf("Content-Length", "content-length", "CONTENT-LENGTH", "Content-length")[r.nextInt(4)]
    private val goodVals = listOf("0", "5", "12", "255", "123456789012345678")
    private val badVals = listOf("", "+5", "-5", "5x", "0x5", "1e3", "5 5", "\u00A05", "5\u00A0", "\u001c5", "5\u001f", "\u000b5", "\u000c5", "\u2003" + "5", "٥", "1234567890123456789", "5.0")

    /** oracle: the value of the whole header list, or null for a framing error */
    private fun oracle(lines: List<String>): Long? {
        val vals = ArrayList<String>()
        for (l in lines) {
            if (!l.regionMatches(0, "content-length:", 0, 15, true)) continue
            for (v in l.substring(15).split(',')) vals.add(v.trim(' ', '\t'))
        }
        if (vals.isEmpty()) return 0L
        if (vals.any { it.isEmpty() || it.length > 18 || !it.all { c -> c in '0'..'9' } }) return null
        if (vals.distinct().size > 1) return null
        return vals[0].toLong()
    }
    private fun inp(s: String) = BufferedInputStream(s.toByteArray(Charsets.ISO_8859_1).inputStream())

    @Test fun requestContentLengthMatchesTheRfcOracleOnSeededLists() {
        val r = Random(seed); val fails = ArrayList<String>()
        for (i in 0 until 3000) {
            val lines = ArrayList<String>()
            val nLines = r.nextInt(4)
            val good = goodVals[r.nextInt(goodVals.size)]
            repeat(nLines) {
                val items = (0..r.nextInt(3)).map { if (r.nextInt(4) == 0) badVals[r.nextInt(badVals.size)] else if (r.nextInt(5) == 0) goodVals[r.nextInt(goodVals.size)] else good }
                val sep = listOf(",", " , ", ",\t", ", ")[r.nextInt(4)]
                val pad = listOf("", " ", "\t", " \t")[r.nextInt(4)]
                lines.add(nameCase(r) + ":" + pad + items.joinToString(sep) + pad)
                if (r.nextInt(3) == 0) lines.add("X-Other: " + r.nextInt(100))
            }
            val want = oracle(lines)
            val got: Long? = try { Http1.requestContentLength(lines) } catch (e: Http1.BadRequest) { null }
            if (got != want) fails.add("case=$i lines=${lines.map { it.replace("\u00A0", "<NBSP>").replace(Regex("[\\u0000-\\u001f]")) { m -> "<0x" + Integer.toHexString(m.value[0].code) + ">" } }} want=$want got=$got")
        }
        assertTrue("request Content-Length differs from the RFC oracle in ${fails.size} lists:\n" + fails.take(8).joinToString("\n"), fails.isEmpty())
    }

    @Test fun readRequestBodyAgreesWithRequestContentLengthOnWhitespaceVariants() {
        for (v in listOf("\u00A05", "5\u00A0", "\u001c5", "5\u001f", "\u000b5", "\u000c5")) {
            val h = listOf("Content-Length: $v")
            try { Http1.readRequestBody(h, inp("hello" + "GET /next HTTP/1.1\r\n")); fail("[" + v.map { Integer.toHexString(it.code) } + "] must not be a Content-Length") } catch (e: java.io.IOException) { }
        }
        for (v in listOf("5", " 5", "5 ", "\t5\t", "5, 5", "5 ,\t5")) {
            val i = inp("hello" + "GET /next HTTP/1.1\r\n")
            assertEquals("hello", String(Http1.readRequestBody(listOf("Content-Length: $v"), i)))
        }
    }

    @Test fun requestAndResponseContentLengthAgreeOnWhichListsAreErrors() {
        val r = Random(seed + 1); val fails = ArrayList<String>()
        for (i in 0 until 2000) {
            val vs = (0..r.nextInt(3)).map { if (r.nextInt(3) == 0) badVals[r.nextInt(badVals.size)] else goodVals[r.nextInt(2)] }
            val lines = listOf("Content-Length: " + vs.joinToString(", "))
            val a = try { Http1.requestContentLength(lines); true } catch (e: Http1.BadRequest) { false }
            val b = try { Http1.responseContentLength(lines); true } catch (e: java.io.IOException) { false }
            /* the one allowed mismatch: an all-digit value longer than 18 digits. The request side refuses it (no upload can be that long;
               readRequestBody has the same guard); the response side takes anything up to Long.MAX (pinned by RespFramingOracleTest). */
            val bigOnly = vs.any { it.length > 18 && it.all { c -> c in '0'..'9' } && it.toLongOrNull() != null }
            if (a != b && !(bigOnly && !a && b)) fails.add("case=$i value=" + vs.joinToString(",") { v -> v.map { c -> if (c.code < 33 || c.code > 126) "<" + Integer.toHexString(c.code) + ">" else c.toString() }.joinToString("") } + " request=$a response=$b")
        }
        assertTrue("request and response disagree on ${fails.size} lists:\n" + fails.take(8).joinToString("\n"), fails.isEmpty())
    }

    @Test fun duplicateAndEmptyItemsAreErrorsOnBothSides() {
        for (lines in listOf(listOf("Content-Length: 5,"), listOf("Content-Length: ,5"), listOf("Content-Length: 5,,5"), listOf("Content-Length: 5", "Content-Length: 6"), listOf("Content-Length:"))) {
            try { Http1.requestContentLength(lines); fail("request accepted $lines") } catch (e: Http1.BadRequest) { }
            try { Http1.responseContentLength(lines); fail("response accepted $lines") } catch (e: java.io.IOException) { }
        }
        assertEquals(5L, Http1.requestContentLength(listOf("content-length: 5", "Content-Length: 5")))
        assertEquals(0L, Http1.requestContentLength(listOf("Host: a")))
    }
}
