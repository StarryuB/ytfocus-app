package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.BufferedInputStream
import java.io.IOException
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream

class Http1HardenTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private fun inp(s: String) = BufferedInputStream(s.toByteArray(Charsets.ISO_8859_1).inputStream())
    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()

    @Test fun hugeContentLengthIsRefusedNotAllocated() {
        for (n in listOf("2147483647", "2147483648", "99999999999999", "67108865")) {
            try { Http1.readRequestBody(listOf("Content-Length: $n"), inp("abc")); fail("expected IOException for $n") }
            catch (e: IOException) { }
        }
    }
    @Test fun lyingContentLengthWithShortBodyIsEofNotOom() {
        try { Http1.readRequestBody(listOf("Content-Length: 60000000"), inp("abc")); fail() } catch (e: Http1.BodyTooLarge) { /* over the 16 MiB buffered cap, refused before any read */ }
    }
    @Test fun negativeAndHugeChunkSizesRejected() {
        for (sz in listOf("-5", "7fffffff", "ffffffffffff", "-80000000")) {
            try { Http1.readChunked(inp("$sz\r\nabc\r\n0\r\n\r\n")); fail("expected failure for $sz") }
            catch (e: IOException) { } catch (e: NumberFormatException) { }
        }
    }
    @Test fun garbageChunkSizeIsAnException() {
        try { Http1.readChunked(inp("zz\r\nabc\r\n0\r\n\r\n")); fail() } catch (e: java.io.IOException) { }
    }
    @Test fun chunkedTotalIsCapped() {
        /* a 32 MB chunk header is refused before a byte of it is read (BodyTooLarge, an IOException), not after an EOF */
        val chunk = "2000000\r\n"
        try { Http1.readChunked(inp(chunk)); fail() } catch (e: Http1.BodyTooLarge) { }
    }
    @Test fun maxSizedLengthStillWorksForSmallBody() {
        assertEquals("abc", String(Http1.readRequestBody(listOf("Content-Length: 3"), inp("abc"))))
    }
    @Test fun decodeIdentityAndGzip() {
        val raw = "<html>héllo</html>".toByteArray()
        assertArrayEquals(raw, Http1.decodeForRewrite(null, raw))
        assertArrayEquals(raw, Http1.decodeForRewrite("identity", raw))
        assertArrayEquals(raw, Http1.decodeForRewrite(" GZIP ", gz(raw)))
    }
    @Test fun unknownEncodingAndCorruptGzipAreNotDecoded() {
        val raw = "<html>x</html>".toByteArray()
        for (e in listOf("br", "zstd", "gzip, br", "compress")) assertNull(e, Http1.decodeForRewrite(e, raw))
        /* a body with the gzip label that was never compressed is identity, not an undecodable body (see ContentEncodingDecodeTest) */
        assertArrayEquals("not gzip at all".toByteArray(), Http1.decodeForRewrite("gzip", "not gzip at all".toByteArray()))
        val g = gz(raw); g[g.size - 3] = (g[g.size - 3] + 1).toByte()
        assertNull(Http1.decodeForRewrite("gzip", g))
        assertNull(Http1.decodeForRewrite("gzip", g.copyOf(g.size / 2)))
    }
    @Test fun gzipBombIsCapped() {
        val bomb = gz(ByteArray(70 * 1024 * 1024))
        assertTrue(bomb.size < 1024 * 1024)
        assertNull(Http1.decodeForRewrite("gzip", bomb))
    }
}
