package com.ytfocus.app.proxy

import com.ytfocus.app.inject.HtmlProcessor
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.util.zip.GZIPOutputStream
import kotlin.concurrent.thread

/**
 * Behavior tests for the Http1.kt functions of the gzip / rewrite path that no test names: gunzip, gzipIsize, connectionTokens, findHeadClose,
 * dropFront, joinedParts, endMember, enterGate. Each test is named after the function it checks. SYNTHETIC data.
 * gunzip and findHeadClose are private: they are opened by reflection (no product change, same as MultiMemberGzipInTest). endMember (private, in MultiMemberGzipIn),
 * joinedParts (local to readChunked) and dropFront (local to streamHtmlInner) are reached through behavior only they decide.
 * NOT COMPILED, NOT RUN.
 */
class Http1GzipFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val proxyState = ProxyStateRule()

    @Before fun resetGate() { RewriteGate.resetForTest() }
    @After fun resetGateAfter() { RewriteGate.resetForTest() }

    private fun gz(b: ByteArray) = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun bytes(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    private fun callGunzip(data: ByteArray, max: Long = Long.MAX_VALUE, onBytes: (Long) -> Unit = {}): ByteArray {
        val m = Http1::class.java.getDeclaredMethod("gunzip", ByteArray::class.java, Long::class.javaPrimitiveType, kotlin.jvm.functions.Function1::class.java)
        m.isAccessible = true
        try { return m.invoke(Http1, data, max, onBytes) as ByteArray } catch (e: InvocationTargetException) { throw e.cause ?: e }
    }
    private fun gunzipError(data: ByteArray, max: Long = Long.MAX_VALUE): IOException {
        try { callGunzip(data, max) } catch (e: IOException) { return e }
        throw AssertionError("gunzip accepted a body it must refuse")
    }
    private fun headClose(b: ByteArray, from: Int, n: Int): Int {
        val m = Http1::class.java.getDeclaredMethod("findHeadClose", ByteArray::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        m.isAccessible = true
        return m.invoke(Http1, b, from, n) as Int
    }

    // ---------------- gunzip ----------------

    @Test fun gunzip_returnsTheWholeBodyOfOneMemberAndOfManyMembers() {
        val a = bytes("<html><head></head><body>" + "a".repeat(5000) + "</body></html>")
        val b = bytes("tail-" + "b".repeat(300))
        assertArrayEquals(a, callGunzip(gz(a)))
        assertArrayEquals(a + b, callGunzip(gz(a) + gz(b)))
        assertArrayEquals(a + b + a, callGunzip(gz(a) + gz(b) + gz(a)))
    }

    @Test fun gunzip_refusesAnEmptyBodyAndGarbage() {
        assertTrue(gunzipError(ByteArray(0)).message!!.contains("empty gzip body"))
        assertNotNull(gunzipError(bytes("this is not gzip at all, just text")))
        val z = gz(bytes("x".repeat(500)))
        assertNotNull("a cut member is not a body", gunzipError(z.copyOf(z.size - 20)))
    }

    @Test fun gunzip_stopsAtTheCapAndReportsTheRunningTotal() {
        val plain = bytes("p".repeat(100_000))
        val z = gz(plain)
        assertEquals("exactly at the cap is fine", 100_000, callGunzip(z, 100_000).size)
        assertTrue(gunzipError(z, 99_999).message!!.contains("too large"))
        var last = -1L
        callGunzip(z, Long.MAX_VALUE) { last = it }
        assertEquals("onBytes ends at the real size", 100_000L, last)
    }

    // ---------------- endMember ----------------

    @Test fun endMember_checksTheTrailerCrcAndSizeOfEveryMember() {
        val z = gz(bytes("trailer-check-" + "q".repeat(400)))
        val n = z.size
        val badCrc = z.copyOf(); badCrc[n - 8] = (badCrc[n - 8].toInt() xor 0x55).toByte()
        assertTrue(gunzipError(badCrc).message!!.contains("crc mismatch"))
        val badSize = z.copyOf(); badSize[n - 4] = (badSize[n - 4].toInt() xor 0x01).toByte()
        assertTrue(gunzipError(badSize).message!!.contains("size mismatch"))
        assertTrue(gunzipError(z.copyOf(n - 3)).message!!.contains("truncated gzip trailer"))
        /* a bad FIRST member is refused even when a good one follows (every member is checked, not only the last) */
        val good = gz(bytes("second-member"))
        assertTrue(gunzipError(badCrc + good).message!!.contains("crc mismatch"))
        assertNotNull(callGunzip(z + good))
    }

    // ---------------- gzipIsize ----------------

    @Test fun gzipIsize_readsTheLastFourBytesLittleEndianUnsigned() {
        assertEquals(1000L, Http1.gzipIsize(gz(ByteArray(1000))))
        val d = ByteArray(40); d[36] = 1; d[37] = 2; d[38] = 3; d[39] = 4
        assertEquals(0x04030201L, Http1.gzipIsize(d))
        val hi = ByteArray(40); hi[39] = 0x80.toByte()
        assertEquals("the top bit is not a sign", 2147483648L, Http1.gzipIsize(hi))
        val all = ByteArray(40) { 0xff.toByte() }
        assertEquals(4294967295L, Http1.gzipIsize(all))
    }

    @Test fun gzipIsize_isMinusOneWhenThereIsNoUsableTrailer() {
        assertEquals(-1L, Http1.gzipIsize(ByteArray(0)))
        assertEquals(-1L, Http1.gzipIsize(ByteArray(18) { 0xff.toByte() }))
        assertEquals(4294967295L, Http1.gzipIsize(ByteArray(19) { 0xff.toByte() }))
    }

    @Test fun gzipIsize_ofConcatenatedMembersIsTheLastMembersSize() {
        val a = ByteArray(700); val b = ByteArray(50)
        assertEquals(50L, Http1.gzipIsize(gz(a) + gz(b)))
    }

    // ---------------- connectionTokens ----------------

    @Test fun connectionTokens_collectsEveryTokenOfEveryConnectionLineLowerCased() {
        val h = listOf("Host: x", "Connection: Keep-Alive, Upgrade", "connection:\tclose ,, X-Foo ", "CONNECTION: TE", "Content-Length: 5")
        assertEquals(setOf("keep-alive", "upgrade", "close", "x-foo", "te"), Http1.connectionTokens(h))
    }

    @Test fun connectionTokens_ignoresOtherHeadersWhoseNameOnlyLooksLikeConnection() {
        val h = listOf("Connectionx: nope", "X-Connection: no", "Proxy-Connection: keep-alive", "Connection", "Connection:", "Connection: , ,")
        assertTrue(Http1.connectionTokens(h).isEmpty())
        assertTrue(Http1.connectionTokens(emptyList()).isEmpty())
    }

    // ---------------- findHeadClose ----------------

    @Test fun findHeadClose_findsTheCloseTagInAnyCaseAndNothingElse() {
        assertEquals(6, headClose(bytes("<html></head><body>"), 0, 19))
        assertEquals(6, headClose(bytes("<html></HEAD><body>"), 0, 19))
        assertEquals(6, headClose(bytes("<html></hEaD><body>"), 0, 19))
        assertEquals(-1, headClose(bytes("<html><head><body>"), 0, 18))
        assertEquals("a tag with other letters is not it", -1, headClose(bytes("<html></hxad><body>"), 0, 19))
        assertEquals("the open tag is not the close tag", -1, headClose(bytes("<head>"), 0, 6))
        assertEquals(-1, headClose(ByteArray(0), 0, 0))
    }

    @Test fun findHeadClose_honoursFromAndTheEndLimit() {
        val b = bytes("<a></head>xx</head>yy")
        assertEquals(3, headClose(b, 0, b.size))
        assertEquals("from on the tag finds it", 3, headClose(b, 3, b.size))
        assertEquals("from after the first finds the second", 12, headClose(b, 4, b.size))
        assertEquals(-1, headClose(b, 13, b.size))
        assertEquals("a negative from starts at 0", 3, headClose(b, -5, b.size))
        assertEquals("n cuts the tag in half: not found", -1, headClose(b, 0, 8))
        assertEquals("n just holds the six bytes", 3, headClose(b, 0, 9))
        assertEquals("bytes past n are not looked at", -1, headClose(b, 4, 17))
    }

    // ---------------- joinedParts ----------------

    private class Spill { val s = arrayOfNulls<Http1.ChunkSpill>(1) }
    private fun chunk(b: ByteArray) = bytes(Integer.toHexString(b.size) + "\r\n") + b + bytes("\r\n")

    @Test fun joinedParts_keepsSmallAndBigChunksInArrivalOrderWhenTheCapEndsTheBuffering() {
        val big1 = ByteArray(10_000) { 'A'.code.toByte() }
        val small = bytes("hello")
        val big2 = ByteArray(9_000) { 'B'.code.toByte() }
        val small2 = bytes("abc")
        /* the last chunk announces 32 MiB: past MAX_CHUNKED the buffer so far is returned joined and the spill says where the stream stands */
        val wire = chunk(small) + chunk(big1) + chunk(small2) + chunk(big2) + bytes("2000000\r\n")
        val sp = Spill()
        val got = Http1.readChunked(BufferedInputStream(wire.inputStream()), null, null, sp.s)
        assertArrayEquals(small + big1 + small2 + big2, got)
        assertNotNull(sp.s[0])
        assertEquals(0x2000000L, sp.s[0]!!.leftInChunk)
    }

    @Test fun joinedParts_ofNothingIsAnEmptyArrayWhenTheFirstChunkIsOverTheCap() {
        val sp = Spill()
        val got = Http1.readChunked(BufferedInputStream(bytes("2000000\r\n").inputStream()), null, null, sp.s)
        assertEquals(0, got.size)
        assertEquals(0x2000000L, sp.s[0]!!.leftInChunk)
    }

    // ---------------- dropFront ----------------

    @Test fun dropFront_trimsTheSentPiecesOfTheStreamedTailWithoutLosingOrRepeatingBytes() {
        /* a page far past the head, sent in odd-sized writes so that the tail holds several parts and a cut lands inside one: every byte must arrive once, in order */
        val sb = StringBuilder("<!doctype html><html><head><title>t</title></head><body>")
        var k = 0
        while (sb.length < 300_000) { sb.append("<p>row ").append(k++).append(" ").append("x".repeat(97)).append("</p><script>var v").append(k).append("=1;</script>") }
        sb.append("</body></html>")
        val body = bytes(sb.toString())
        FakeTlsOrigin { s, _, _ ->
            val o = s.outputStream
            o.write(bytes("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${body.size}\r\n\r\n")); o.flush()
            var p = 0; var step = 1777
            while (p < body.size) { val n = minOf(step, body.size - p); o.write(body, p, n); o.flush(); p += n; step = if (step > 5000) 613 else step + 911; Thread.sleep(2) }
        }.use { origin ->
            val out = ByteArrayOutputStream(); var err: Throwable? = null
            val pool = origin.pool()
            val th = thread { try { Http1.relay(BufferedInputStream(bytes("GET /watch?v=x HTTP/1.1\r\nHost: www.youtube.com\r\n\r\n").inputStream()), out, "www.youtube.com", pool, HtmlProcessor { h, _, _ -> h }) } catch (e: Throwable) { err = e } }
            th.join(60_000)
            assertFalse("relay did not end", th.isAlive)
            assertNull("relay threw: $err", err)
            val wire = out.toByteArray()
            val at = String(wire, Charsets.ISO_8859_1).indexOf("\r\n\r\n") + 4
            val got = dechunk(wire, at)
            assertEquals(body.size, got.size)
            assertArrayEquals(body, got)
        }
    }

    private fun dechunk(w: ByteArray, from: Int): ByteArray {
        val o = ByteArrayOutputStream(); var p = from
        while (true) {
            var e = p; while (!(w[e] == '\r'.code.toByte() && w[e + 1] == '\n'.code.toByte())) e++
            val n = String(w, p, e - p, Charsets.ISO_8859_1).substringBefore(';').trim().toInt(16)
            if (n == 0) return o.toByteArray()
            o.write(w, e + 2, n); p = e + 2 + n + 2
        }
    }

    // ---------------- enterGate ----------------

    @Test fun enterGate_givesAtMostLimitPlacesAndRefusesTheRestUnlessForced() {
        RewriteGate.LIMIT = 2
        val a = BodyHold(); val b = BodyHold(); val c = BodyHold(); val d = BodyHold()
        assertTrue(a.enterGate()); assertTrue(b.enterGate())
        assertFalse("the third is refused, no waiting", c.enterGate())
        assertTrue("forced goes over the limit", c.enterGate(force = true))
        assertFalse(d.enterGate())
        a.all(); b.all(); c.all(); d.all()
    }

    @Test fun enterGate_isIdempotentPerHoldAndALeaveGivesTheSlotBackOnce() {
        RewriteGate.LIMIT = 2
        val a = BodyHold(); val b = BodyHold(); val c = BodyHold(); val d = BodyHold()
        assertTrue(a.enterGate()); assertTrue("a second ask by the holder takes no second place", a.enterGate())
        assertTrue(b.enterGate())
        assertFalse(c.enterGate())
        a.leaveGate(); a.leaveGate()
        assertTrue("one place is back", c.enterGate())
        assertFalse("a double leave did not give two", d.enterGate())
        b.all(); assertTrue("all() leaves the gate", d.enterGate())
        c.all(); d.all(); a.all()
    }
}
