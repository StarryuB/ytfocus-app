package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.lang.reflect.InvocationTargetException
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.Deflater
import kotlin.concurrent.thread

/**
 * Behavior tests for the Http1.kt functions no test names: skipTrailers, skipZero, startMember, tooLarge, tryAcquire, writeChunk.
 * skipTrailers is private in ChunkedIn: read the body of a chunked stream and look at what is left on the wire and at onTrailerCut.
 * skipZero and startMember are private in MultiMemberGzipIn: reached through Http1.gunzip (reflection, same as Http1GzipFunctionsTest) with hand-built members.
 * tooLarge and writeChunk are private in Http1: reflection. tryAcquire is on TailBudget and BodyBudget: called directly.
 * SYNTHETIC data. NOT COMPILED, NOT RUN.
 */
class Http1TailFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val proxyState = ProxyStateRule()

    @Before fun reset() { TailBudget.resetForTest(); BodyBudget.resetForTest() }
    @After fun resetAfter() { TailBudget.resetForTest(); BodyBudget.resetForTest() }

    private fun ascii(s: String) = s.toByteArray(StandardCharsets.ISO_8859_1)

    // ---------------- skipTrailers ----------------
    private class Run(val body: ByteArray, val cuts: Int, val eofAtEnd: Boolean, val left: ByteArray)
    private fun readChunked(wire: ByteArray): Run {
        var cuts = 0
        val bin = BufferedInputStream(ByteArrayInputStream(wire))
        val c = Http1.ChunkedIn(bin) { cuts++ }
        val body = c.readBytes()
        return Run(body, cuts, c.eofAtEnd, bin.readBytes())
    }
    private fun trailerLines(count: Int, len: Int, last: Int = len) = (1..count).joinToString("") { i -> "x".repeat(if (i == count) last else len) + "\r\n" }

    @Test fun skipTrailers_noTrailerEndsAtTheBlankLine() {
        val r = readChunked(ascii("3\r\nabc\r\n0\r\n\r\nNEXT"))
        assertEquals("abc", String(r.body, StandardCharsets.ISO_8859_1))
        assertEquals(0, r.cuts); assertFalse(r.eofAtEnd)
        assertEquals("the next message is untouched", "NEXT", String(r.left, StandardCharsets.ISO_8859_1))
    }

    @Test fun skipTrailers_consumesEveryTrailerLineAndStopsAtTheBlankLine() {
        val r = readChunked(ascii("0\r\nX-A: b\r\nX-B: c\r\n\r\nNEXT"))
        assertEquals(0, r.body.size); assertEquals(0, r.cuts); assertFalse(r.eofAtEnd)
        assertEquals("NEXT", String(r.left, StandardCharsets.ISO_8859_1))
    }

    @Test fun skipTrailers_exactlyTheCapIsNotCut() {
        val r = readChunked(ascii("0\r\n" + trailerLines(256, 1024) + "\r\nNEXT"))
        assertEquals(0, r.cuts)
        assertEquals("NEXT", String(r.left, StandardCharsets.ISO_8859_1))
    }

    @Test fun skipTrailers_oneByteOverTheCapCutsAndLeavesTheRestUnread() {
        val r = readChunked(ascii("0\r\n" + trailerLines(256, 1024, 1025) + "\r\nNEXT"))
        assertEquals(1, r.cuts)
        assertEquals("the blank line and what follows stay on the wire", "\r\nNEXT", String(r.left, StandardCharsets.ISO_8859_1))
        assertEquals(0, r.body.size); assertFalse(r.eofAtEnd)
    }

    @Test fun skipTrailers_aLongTrailerStopsAtTheLineThatCrossedTheCap() {
        val r = readChunked(ascii("0\r\n" + trailerLines(300, 1000) + "\r\n"))
        assertEquals(1, r.cuts)
        assertEquals("lines 264..300 and the blank line are unread", 37 * 1002 + 2, r.left.size)
    }

    @Test fun skipTrailers_endOfStreamAfterTheZeroChunkIsACompleteBodyOnADeadSocket() {
        for (wire in listOf("3\r\nabc\r\n0\r\n", "3\r\nabc\r\n0\r\nX-A: b\r\n", "3\r\nabc\r\n0\r\nX-A: b")) {
            val r = readChunked(ascii(wire))
            assertEquals(wire, "abc", String(r.body, StandardCharsets.ISO_8859_1))
            assertTrue(wire, r.eofAtEnd); assertEquals(0, r.cuts)
        }
    }

    // ---------------- startMember and skipZero (through gunzip) ----------------
    private fun callGunzip(data: ByteArray): ByteArray {
        val m = Http1::class.java.getDeclaredMethod("gunzip", ByteArray::class.java, Long::class.javaPrimitiveType, kotlin.jvm.functions.Function1::class.java)
        m.isAccessible = true
        try { return m.invoke(Http1, data, Long.MAX_VALUE, { _: Long -> }) as ByteArray } catch (e: InvocationTargetException) { throw e.cause ?: e }
    }
    private fun gunzipMessage(data: ByteArray): String {
        try { callGunzip(data) } catch (e: IOException) { return e.message ?: "" }
        throw AssertionError("gunzip accepted a body it must refuse")
    }
    private fun le(v: Long, n: Int) = ByteArray(n) { k -> ((v shr (8 * k)) and 0xff).toByte() }
    private fun hdr(flg: Int) = byteArrayOf(0x1f, 0x8b.toByte(), 8, flg.toByte(), 0, 0, 0, 0, 0, 0xff.toByte())
    private fun raw(d: ByteArray): ByteArray {
        val df = Deflater(Deflater.DEFAULT_COMPRESSION, true); df.setInput(d); df.finish()
        val o = ByteArrayOutputStream(); val t = ByteArray(4096)
        while (!df.finished()) { val n = df.deflate(t); o.write(t, 0, n) }
        df.end(); return o.toByteArray()
    }
    private fun trailer(d: ByteArray) = le(CRC32().also { it.update(d) }.value, 4) + le(d.size.toLong(), 4)
    private fun member(d: ByteArray, extra: ByteArray? = null, name: ByteArray? = null, comment: ByteArray? = null, hcrc: Boolean = false): ByteArray {
        val flg = (if (extra != null) 4 else 0) or (if (name != null) 8 else 0) or (if (comment != null) 16 else 0) or (if (hcrc) 2 else 0)
        var h = hdr(flg)
        if (extra != null) h += le(extra.size.toLong(), 2) + extra
        if (name != null) h += name + byteArrayOf(0)
        if (comment != null) h += comment + byteArrayOf(0)
        if (hcrc) h += byteArrayOf(0x12, 0x34)
        return h + raw(d) + trailer(d)
    }
    private val data = ascii("<html><head></head><body>hello</body></html>")

    @Test fun startMember_readsAHeaderWithoutOptionalFields() {
        assertArrayEquals(data, callGunzip(member(data)))
    }

    @Test fun startMember_skipsEachOptionalFieldTheFlagsName() {
        assertArrayEquals(data, callGunzip(member(data, extra = ascii("abc"))))
        assertArrayEquals(data, callGunzip(member(data, name = ascii("page.html"))))
        assertArrayEquals(data, callGunzip(member(data, comment = ascii("made by a test"))))
        assertArrayEquals(data, callGunzip(member(data, hcrc = true)))
        assertArrayEquals(data, callGunzip(member(data, extra = ascii("abc"), name = ascii("n"), comment = ascii("c"), hcrc = true)))
        assertArrayEquals("an empty extra field", data, callGunzip(member(data, extra = ByteArray(0))))
        assertArrayEquals("an empty name", data, callGunzip(member(data, name = ByteArray(0))))
    }

    @Test fun startMember_everyMemberOfAConcatenatedStreamHasItsOwnHeader() {
        val b = ascii("second")
        assertArrayEquals(data + b + data, callGunzip(member(data, name = ascii("a")) + member(b) + member(data, comment = ascii("z"), hcrc = true)))
    }

    @Test fun startMember_refusesABadMagicOrMethodInEachOfTheThreeBytes() {
        for (i in 0..2) {
            val m = member(data); m[i] = (m[i] + 1).toByte()
            assertEquals("byte $i", "bad gzip magic", gunzipMessage(m))
        }
    }

    @Test fun startMember_aShortHeaderIsTruncatedNotAMagicError() {
        assertEquals("truncated gzip header", gunzipMessage(ascii("x")))
        assertEquals("truncated gzip header", gunzipMessage(hdr(0).copyOf(9)))
        assertEquals("junk shorter than a header after a good member", "truncated gzip header", gunzipMessage(member(data) + ascii("junk!")))
        assertEquals("junk as long as a header after a good member", "bad gzip magic", gunzipMessage(member(data) + ascii("junk!junk!")))
    }

    @Test fun startMember_aHeaderWithNothingAfterItIsATruncatedMember() {
        assertEquals("truncated gzip member", gunzipMessage(hdr(0)))
    }

    @Test fun startMember_truncatedExtraAndHeaderCrcAreRefusedByName() {
        assertEquals("truncated FEXTRA", gunzipMessage(hdr(4)))
        assertEquals("truncated FEXTRA", gunzipMessage(hdr(4) + byteArrayOf(5)))
        assertEquals("length says 10, 3 follow", "truncated FEXTRA", gunzipMessage(hdr(4) + byteArrayOf(10, 0) + ascii("abc")))
        assertEquals("truncated FHCRC", gunzipMessage(hdr(2) + byteArrayOf(1)))
    }

    @Test fun skipZero_aNameOrCommentWithoutItsTerminatorIsTruncated() {
        assertEquals("truncated FNAME", gunzipMessage(hdr(8) + ascii("abc")))
        assertEquals("truncated FNAME", gunzipMessage(hdr(8)))
        assertEquals("truncated FCOMMENT", gunzipMessage(hdr(16) + ascii("abc")))
        assertEquals("the name is complete, the comment is not", "truncated FCOMMENT", gunzipMessage(hdr(8 or 16) + ascii("n") + byteArrayOf(0) + ascii("abc")))
    }

    @Test fun skipZero_stopsAtTheFirstZeroAndCrossesReadBlocks() {
        val long = ByteArray(40_000) { 'a'.code.toByte() }
        assertArrayEquals(data, callGunzip(member(data, name = long)))
        assertArrayEquals(data, callGunzip(member(data, name = long, comment = long)))
    }

    // ---------------- tooLarge and writeChunk ----------------
    private class Rec : OutputStream() {
        val buf = ByteArrayOutputStream(); var flushes = 0
        override fun write(b: Int) { buf.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) { buf.write(b, off, len) }
        override fun flush() { flushes++ }
        fun text() = String(buf.toByteArray(), StandardCharsets.ISO_8859_1)
    }
    private fun callTooLarge(out: OutputStream): Boolean {
        val m = Http1::class.java.getDeclaredMethod("tooLarge", OutputStream::class.java); m.isAccessible = true
        return m.invoke(Http1, out) as Boolean
    }
    private fun callWriteChunk(out: OutputStream, d: ByteArray, off: Int, len: Int) {
        val m = Http1::class.java.getDeclaredMethod("writeChunk", OutputStream::class.java, ByteArray::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType); m.isAccessible = true
        try { m.invoke(Http1, out, d, off, len) } catch (e: InvocationTargetException) { throw e.cause ?: e }
    }

    @Test fun tooLarge_answers413ClosesAndFlushes() {
        val o = Rec()
        assertFalse("the connection is not kept", callTooLarge(o))
        assertEquals("HTTP/1.1 413 Payload Too Large\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", o.text())
        assertTrue(o.flushes >= 1)
    }

    @Test fun tooLarge_aBrokenClientStreamStillReturnsFalse() {
        val dead = object : OutputStream() { override fun write(b: Int) { throw IOException("gone") } override fun write(b: ByteArray, off: Int, len: Int) { throw IOException("gone") } }
        assertFalse(callTooLarge(dead))
    }

    @Test fun writeChunk_framesTheBytesWithALowercaseHexLength() {
        val o = Rec(); val d = ascii("abcdefghijklmnopqrstuvwxyz")
        callWriteChunk(o, d, 0, d.size)
        assertEquals("1a\r\nabcdefghijklmnopqrstuvwxyz\r\n", o.text())
        for ((n, hex) in listOf(1 to "1", 15 to "f", 16 to "10", 255 to "ff", 4096 to "1000")) {
            val x = Rec(); callWriteChunk(x, ByteArray(n) { 'q'.code.toByte() }, 0, n)
            assertEquals(hex + "\r\n" + "q".repeat(n) + "\r\n", x.text())
        }
    }

    @Test fun writeChunk_writesOnlyTheRequestedRange() {
        val o = Rec(); callWriteChunk(o, ascii("0123456789"), 3, 4)
        assertEquals("4\r\n3456\r\n", o.text())
    }

    @Test fun writeChunk_aZeroOrNegativeLengthWritesNothing() {
        val o = Rec()
        callWriteChunk(o, ascii("abc"), 0, 0)
        callWriteChunk(o, ascii("abc"), 1, -1)
        assertEquals("a zero chunk would end the body", "", o.text())
    }

    // ---------------- tryAcquire ----------------
    @Test fun tailBudgetTryAcquire_grantsUpToTheLimitAndRefusesBeyondWithoutCharging() {
        TailBudget.LIMIT = 100
        assertTrue(TailBudget.tryAcquire(60)); assertEquals(60, TailBudget.inUse())
        assertFalse("61 more would pass the limit", TailBudget.tryAcquire(41)); assertEquals(60, TailBudget.inUse())
        assertTrue("exactly the limit is allowed", TailBudget.tryAcquire(40)); assertEquals(100, TailBudget.inUse())
        assertFalse(TailBudget.tryAcquire(1)); assertEquals(100, TailBudget.inUse())
        TailBudget.release(10)
        assertTrue(TailBudget.tryAcquire(10)); assertEquals(100, TailBudget.inUse())
    }

    @Test fun tailBudgetTryAcquire_aRequestOverTheWholeLimitIsRefusedEvenWhenNobodyHoldsAnything() {
        TailBudget.LIMIT = 100
        assertFalse(TailBudget.tryAcquire(101)); assertEquals(0, TailBudget.inUse())
    }

    @Test fun tailBudgetTryAcquire_manyThreadsNeverGrantMoreThanTheLimit() {
        TailBudget.LIMIT = 250
        val ok = java.util.concurrent.atomic.AtomicInteger()
        val ts = (1..8).map { thread { repeat(100) { if (TailBudget.tryAcquire(1)) ok.incrementAndGet() } } }
        ts.forEach { it.join() }
        assertEquals(250, ok.get()); assertEquals(250, TailBudget.inUse())
    }

    @Test fun bodyBudgetTryAcquire_grantsUpToTheLimitAndRefusesBeyondWithoutCharging() {
        BodyBudget.LIMIT = 100
        assertTrue(BodyBudget.tryAcquire(60)); assertEquals(60, BodyBudget.inUse())
        assertFalse(BodyBudget.tryAcquire(41)); assertEquals(60, BodyBudget.inUse())
        assertTrue(BodyBudget.tryAcquire(40)); assertEquals(100, BodyBudget.inUse())
        assertFalse(BodyBudget.tryAcquire(1)); assertEquals(100, BodyBudget.inUse())
    }

    @Test fun bodyBudgetTryAcquire_nothingToChargeIsAlwaysGranted() {
        BodyBudget.LIMIT = 100
        assertTrue(BodyBudget.tryAcquire(100))
        assertTrue(BodyBudget.tryAcquire(0)); assertTrue(BodyBudget.tryAcquire(-5))
        assertEquals("zero and negative charge nothing and give nothing back", 100, BodyBudget.inUse())
    }

    @Test fun bodyBudgetTryAcquire_aloneDoesNotMeanAdmittedThatIsTryAcquireOrAlone() {
        BodyBudget.LIMIT = 100
        assertFalse(BodyBudget.tryAcquire(101)); assertEquals(0, BodyBudget.inUse())
    }

    @Test fun bodyBudgetTryAcquire_recordsThePeakOfGrantsOnly() {
        BodyBudget.LIMIT = 100
        BodyBudget.tryAcquire(60); BodyBudget.tryAcquire(40)
        assertEquals(100, BodyBudget.peak())
        BodyBudget.tryAcquire(1)
        BodyBudget.release(70)
        BodyBudget.tryAcquire(10)
        assertEquals("a refusal and a release do not move the peak", 100, BodyBudget.peak())
    }

    @Test fun bodyBudgetTryAcquire_manyThreadsNeverGrantMoreThanTheLimit() {
        BodyBudget.LIMIT = 250
        val ok = java.util.concurrent.atomic.AtomicInteger()
        val ts = (1..8).map { thread { repeat(100) { if (BodyBudget.tryAcquire(1)) ok.incrementAndGet() } } }
        ts.forEach { it.join() }
        assertEquals(250, ok.get()); assertEquals(250, BodyBudget.inUse())
    }
}
