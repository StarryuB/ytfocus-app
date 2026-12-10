package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The small pure decisions of relayImpl (keep-alive, request transfer codings, line reading), tested against RFC 9110 7.6.1 / 9112 6.1 / 9.6 / 2.2. */
class Http1RelaySeamTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun line(s: String) = Http1.readAsciiLine(BufferedInputStream(s.toByteArray(Charsets.ISO_8859_1).inputStream()))

    /** RFC 9110 7.6.1: Connection is a list, across lines; "close" anywhere means the connection is closed after this message. */
    @Test fun closeAnywhereInAnyConnectionLineEndsKeepAlive() {
        for (h in listOf(listOf("Connection: close"), listOf("connection: Close"), listOf("Connection: keep-alive, close"), listOf("Connection: close, TE"),
            listOf("Connection: keep-alive", "Connection: close"), listOf("Host: a", "CONNECTION:\tclose "), listOf("Connection: te,\tclose")))
            assertFalse("close in $h", Http1.clientWantsKeepAlive(h))
    }
    @Test fun noCloseTokenMeansKeepAlive() {
        for (h in listOf(emptyList<String>(), listOf("Connection: keep-alive"), listOf("Connection: closed"), listOf("Connection: x-close"), listOf("Connection: keep-alive, te"), listOf("X-Connection: close"), listOf("Host: close")))
            assertTrue("keep-alive for $h", Http1.clientWantsKeepAlive(h))
    }

    @Test fun transferCodingsAreSplitLowercasedAndTrimmedAcrossLines() {
        assertNull(Http1.requestTransferCodings(listOf("Host: a", "Content-Length: 5")))
        assertNull(Http1.requestTransferCodings(listOf("Transfer-Encoding:", "Transfer-Encoding: ,")))
        assertEquals(listOf("chunked"), Http1.requestTransferCodings(listOf("transfer-ENCODING:  Chunked\t")))
        assertEquals(listOf("gzip", "chunked"), Http1.requestTransferCodings(listOf("Transfer-Encoding: gzip, chunked")))
        assertEquals(listOf("gzip", "chunked"), Http1.requestTransferCodings(listOf("Transfer-Encoding: gzip", "Transfer-Encoding: chunked")))
        assertEquals(listOf("chunked"), Http1.requestTransferCodings(listOf("Transfer-Encoding: chunked", "X-Transfer-Encoding: gzip")))
        assertEquals(listOf("chunked\u00A0"), Http1.requestTransferCodings(listOf("Transfer-Encoding: chunked\u00A0")))
    }
    @Test fun onlyOneChunkedIsSupported() {
        assertFalse(Http1.requestTransferCodingUnsupported(null))
        assertFalse(Http1.requestTransferCodingUnsupported(listOf("chunked")))
        for (c in listOf(listOf("gzip"), listOf("identity"), listOf("chunked", "gzip"), listOf("gzip", "chunked"), listOf("xchunked"), listOf("chunked", "chunked"), listOf("chunked\u00A0")))
            assertTrue("501 for $c", Http1.requestTransferCodingUnsupported(c))
    }
    @Test fun seededTransferEncodingValuesAgreeWithTheTokenOracle() {
        val r = Random(0x7E7E); val pool = listOf("chunked", "Chunked", "CHUNKED", "gzip", "identity", "xchunked", "chunked;q=1", "", " ", "\t", "br")
        repeat(2000) {
            val lines = (0..r.nextInt(3)).map { "Transfer-Encoding: " + (0..r.nextInt(3)).joinToString(",") { pool[r.nextInt(pool.size)] } }
            val toks = lines.flatMap { it.substringAfter(':').split(',') }.map { it.trim(' ', '\t').lowercase() }.filter { it.isNotEmpty() }
            assertEquals(lines.toString(), toks.ifEmpty { null }, Http1.requestTransferCodings(lines))
            assertEquals(lines.toString(), toks.isNotEmpty() && (toks.any { it != "chunked" } || toks.size > 1), Http1.requestTransferCodingUnsupported(Http1.requestTransferCodings(lines)))
        }
    }

    // RFC 9112 2.2: a bare CR is not a line end. Reject it or replace it with SP; never delete it (that would glue "a<CR>b" into "ab" and turn "Transfer-Encoding<CR>: chunked" into a valid name).
    @Test fun aCrThatIsNotBeforeLfBecomesASpaceNotNothing() {
        assertEquals("X: a b", line("X: a\rb\r\n"))
        assertEquals("X: a b", line("X: a\rb\n"))
        assertEquals("X: a  b", line("X: a\r\rb\r\n"))
        assertEquals("X: a ", line("X: a\r\r\n"))
    }
    @Test fun aCrInAHeaderNameMakesTheNameInvalid() {
        for (l in listOf("Transfer-Encoding\r: chunked", "Content-Length\r: 5", "Trans\rfer-Encoding: chunked")) assertFalse(l, Http1.validRequestHeaderLine(line(l + "\r\n")))
    }
    @Test fun plainLineEndsAreUnchanged() {
        assertEquals("abc", line("abc\r\n")); assertEquals("abc", line("abc\n")); assertEquals("", line("\r\n")); assertEquals("", line("\n"))
        val i = BufferedInputStream("a\r\nb\nc\r\n".toByteArray().inputStream())
        assertEquals("a", Http1.readAsciiLine(i)); assertEquals("b", Http1.readAsciiLine(i)); assertEquals("c", Http1.readAsciiLine(i))
    }
}
