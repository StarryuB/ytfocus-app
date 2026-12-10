package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Random
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.GZIPInputStream

/**
 * lane/gzip-pull-test. Byte-for-byte identity of Http1's private MultiMemberGzipIn (opened by reflection: no product change) against the JDK's GZIPInputStream
 * and against the expected plain bytes, for every way the source can be cut (1 byte at a time up to the whole body) and every way the reader can read
 * (read() of one byte, read(b, o, 1), 7, 8192). Pins the behaviour BEFORE the pull() copies are optimised: a later change must keep every assert here.
 * New (no existing test reaches the class directly; RelayLimits/EncodingRewrite/ResponseFuzz go through the whole relay). SYNTHETIC data. NOT COMPILED, NOT RUN.
 * Where the class is STRICTER than the JDK (garbage after a member, truncated last member, CRC/ISIZE) the asserts say so: it throws IOException, GZIPInputStream stops quietly or throws EOF.
 */
class MultiMemberGzipInTest {
    @get:Rule val proxyState = ProxyStateRule()

    private fun open(src: InputStream, max: Long = Long.MAX_VALUE, onBytes: (Long) -> Unit = {}): InputStream {
        val c = Class.forName("com.ytfocus.app.proxy.Http1\$MultiMemberGzipIn")
        val k = c.declaredConstructors.first { it.parameterCount == 3 }
        k.isAccessible = true
        return k.newInstance(src, max, onBytes) as InputStream
    }
    /** A source that returns at most [k] bytes per read, so a header, a deflate block or a trailer is cut anywhere. */
    private class Dribble(private val b: ByteArray, private val k: Int) : InputStream() {
        private var p = 0
        override fun read(): Int = if (p >= b.size) -1 else b[p++].toInt() and 0xff
        override fun read(buf: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (p >= b.size) return -1
            val n = minOf(k, len, b.size - p); System.arraycopy(b, p, buf, off, n); p += n; return n
        }
    }
    /** Reads to the end with reads of [readSize] bytes (0 = the single-byte read()). Returns what arrived and the exception that ended it, if any. */
    private class Got(val bytes: ByteArray, val err: Throwable?)
    private fun readAll(s: InputStream, readSize: Int): Got {
        val out = ByteArrayOutputStream(); val buf = ByteArray(maxOf(readSize, 1))
        try {
            while (true) {
                if (readSize == 0) { val c = s.read(); if (c < 0) break; out.write(c) }
                else { val r = s.read(buf, 0, readSize); if (r < 0) break; assertTrue("read returned 0 for a non-empty request", r > 0); out.write(buf, 0, r) }
            }
        } catch (e: Throwable) { return Got(out.toByteArray(), e) }
        return Got(out.toByteArray(), null)
    }

    /** A gzip member built by hand so every header flag can be set. */
    private fun member(data: ByteArray, extra: ByteArray? = null, name: String? = null, comment: String? = null, hcrc: Boolean = false): ByteArray {
        val o = ByteArrayOutputStream()
        var flg = 0
        if (hcrc) flg = flg or 2; if (extra != null) flg = flg or 4; if (name != null) flg = flg or 8; if (comment != null) flg = flg or 16
        o.write(byteArrayOf(0x1f, 0x8b.toByte(), 8, flg.toByte(), 0, 0, 0, 0, 0, 255.toByte()))
        if (extra != null) { o.write(extra.size and 0xff); o.write((extra.size shr 8) and 0xff); o.write(extra) }
        if (name != null) { o.write(name.toByteArray(Charsets.ISO_8859_1)); o.write(0) }
        if (comment != null) { o.write(comment.toByteArray(Charsets.ISO_8859_1)); o.write(0) }
        if (hcrc) { val c = CRC32(); c.update(o.toByteArray()); val v = c.value.toInt() and 0xffff; o.write(v and 0xff); o.write(v shr 8) }
        val d = Deflater(Deflater.DEFAULT_COMPRESSION, true); d.setInput(data); d.finish()
        val tmp = ByteArray(8192)
        while (!d.finished()) { val n = d.deflate(tmp); o.write(tmp, 0, n) }
        d.end()
        val c = CRC32(); c.update(data)
        for (v in listOf(c.value, data.size.toLong())) for (i in 0 until 4) o.write(((v shr (8 * i)) and 0xff).toInt())
        return o.toByteArray()
    }
    private fun plain(seed: Long, n: Int, compressible: Boolean): ByteArray {
        val r = Random(seed)
        return if (compressible) ByteArray(n) { ("abcdefgh <b>x</b>\n")[(it + r.nextInt(2)) % 17].code.toByte() } else ByteArray(n).also { r.nextBytes(it) }
    }
    private fun cat(vararg p: ByteArray): ByteArray { val o = ByteArrayOutputStream(); for (x in p) o.write(x); return o.toByteArray() }
    private val sourceCuts = listOf(1, 2, 3, 7, 10, 11, 17, 100, 4096, 16 * 1024, 1 shl 20)
    private val readSizes = listOf(0, 1, 7, 8192)

    private fun assertDecodes(label: String, wire: ByteArray, expected: ByteArray) {
        assertArrayEquals("$label: fixture agrees with the JDK", expected, GZIPInputStream(ByteArrayInputStream(wire)).readBytes())
        for (cut in sourceCuts) for (rs in readSizes) {
            val g = readAll(open(Dribble(wire, cut)), rs)
            assertNull("$label cut=$cut read=$rs threw ${g.err}", g.err)
            assertArrayEquals("$label cut=$cut read=$rs", expected, g.bytes)
        }
    }

    @Test fun oneMemberAtEverySizeAndCut() {
        for (n in listOf(0, 1, 2, 9, 10, 11, 255, 256, 257, 4095, 4096, 4097, 16383, 16384, 16385, 70_000)) for (comp in listOf(true, false)) {
            val d = plain(n.toLong(), n, comp)
            assertDecodes("n=$n comp=$comp", member(d), d)
        }
    }
    @Test fun manyMembersConcatenated() {
        val parts = (0 until 40).map { plain(it.toLong(), (it * 997) % 5000, it % 2 == 0) }
        assertDecodes("40 members", cat(*parts.map { member(it) }.toTypedArray()), cat(*parts.toTypedArray()))
    }
    @Test fun emptyMembersAtTheStartTheMiddleAndTheEnd() {
        val a = plain(1, 300, true); val b = plain(2, 300, false); val e = member(ByteArray(0))
        assertDecodes("empty first", cat(e, member(a)), a)
        assertDecodes("empty middle", cat(member(a), e, e, member(b)), cat(a, b))
        assertDecodes("empty last", cat(member(a), e), a)
        assertDecodes("only empties", cat(e, e, e), ByteArray(0))
    }
    @Test fun headerFlagsAreSkippedWhereverTheSourceIsCut() {
        val d = plain(5, 1000, true)
        val variants = listOf(
            "fextra" to member(d, extra = ByteArray(300) { it.toByte() }),
            "fextra0" to member(d, extra = ByteArray(0)),
            "fname" to member(d, name = "page.html"),
            "fcomment" to member(d, comment = "a comment with spaces"),
            "fhcrc" to member(d, hcrc = true),
            "all" to member(d, extra = ByteArray(5) { 7 }, name = "n", comment = "c", hcrc = true))
        for ((label, w) in variants) assertDecodes(label, w, d)
        assertDecodes("flagged members in a row", cat(variants[0].second, variants[5].second, variants[1].second), cat(d, d, d))
    }

    // ---------- the class is stricter than the JDK: anything not whole to the last byte is an IOException
    @Test fun aTruncatedLastMemberThrowsAtEveryCutPoint() {
        val a = plain(7, 2000, true); val b = plain(8, 3000, false)
        val first = member(a); val last = member(b)
        for (k in 1 until last.size) {   /* k = 0 would be a clean end after the first member */
            val wire = cat(first, last.copyOf(k))
            for (rs in listOf(0, 8192)) {
                val g = readAll(open(Dribble(wire, 13)), rs)
                assertTrue("cut at $k/${last.size} read=$rs: IOException expected, got ${g.err}", g.err is IOException)
                assertTrue("what arrived before the error is a prefix of the plain bytes (cut $k)", cat(a, b).copyOf(g.bytes.size).contentEquals(g.bytes))
            }
        }
    }
    @Test fun aCleanEndAfterTheLastMemberIsNotAnError() {
        val a = plain(9, 500, true)
        val g = readAll(open(Dribble(member(a), 3)), 0)
        assertNull(g.err); assertArrayEquals(a, g.bytes)
        assertEquals("read after the end stays -1", -1, open(ByteArrayInputStream(member(a))).also { readAll(it, 8192) }.read())
    }
    @Test fun garbageAfterAMemberThrowsAndTheMemberBeforeItArrivedWhole() {
        val a = plain(10, 1500, true)
        val garbages = listOf(ByteArray(1) { 0x42 }, ByteArray(5) { 1 }, ByteArray(9) { 0x1f }, ByteArray(10) { 0 }, ByteArray(20) { 0x55 },
            byteArrayOf(0x1f, 0x8b.toByte(), 9, 0, 0, 0, 0, 0, 0, 0),   /* right magic, method 9 */
            "HTTP/1.1 200 OK\r\n\r\n".toByteArray())
        for ((i, junk) in garbages.withIndex()) for (cut in listOf(1, 10, 1 shl 20)) for (rs in listOf(0, 8192)) {
            val g = readAll(open(Dribble(cat(member(a), junk), cut)), rs)
            assertTrue("junk #$i cut=$cut read=$rs: IOException expected, got ${g.err}", g.err is IOException)
            assertArrayEquals("junk #$i: the member before the junk arrived whole", a, g.bytes)
        }
    }
    @Test fun aWrongCrcOrIsizeThrows() {
        val d = plain(11, 3000, false)
        for (which in listOf("crc" to 8, "isize" to 4)) {
            val w = member(d).also { it[it.size - which.second] = (it[it.size - which.second].toInt() xor 1).toByte() }
            for (cut in listOf(1, 1 shl 20)) {
                val g = readAll(open(Dribble(w, cut)), 8192)
                assertTrue("${which.first} cut=$cut: IOException expected, got ${g.err}", g.err is IOException)
            }
        }
    }
    @Test fun badMagicMethodAndACorruptDeflateStreamThrow() {
        val d = plain(12, 500, true)
        val badMagic = member(d).also { it[0] = 0 }
        val badMethod = member(d).also { it[2] = 7 }
        val corrupt = member(d).also { for (i in 12 until 20) it[i] = 0xff.toByte() }
        for ((label, w) in listOf("magic" to badMagic, "method" to badMethod, "deflate" to corrupt)) {
            val g = readAll(open(Dribble(w, 5)), 0)
            assertTrue("$label: IOException expected, got ${g.err}", g.err is IOException)
        }
    }
    @Test fun anEmptySourceIsAnEmptyStreamNotAnError() {
        val g = readAll(open(ByteArrayInputStream(ByteArray(0))), 0)
        assertNull(g.err); assertEquals(0, g.bytes.size)
    }

    // ---------- the cap and the byte counter
    @Test fun theCapStopsTheDecodeAtTheFirstByteOverIt() {
        val d = plain(13, 10_000, true); val w = cat(member(d), member(d))
        val ok = readAll(open(Dribble(w, 100), 20_000), 8192)
        assertNull("exactly the cap is allowed", ok.err); assertEquals(20_000, ok.bytes.size)
        val over = readAll(open(Dribble(w, 100), 19_999), 8192)
        assertTrue("one byte over the cap is an IOException, got ${over.err}", over.err is IOException)
        assertTrue("no more than the cap was handed out", over.bytes.size <= 19_999)
    }
    @Test fun onBytesSeesTheRunningTotalAndEndsAtTheRealSize() {
        val parts = listOf(plain(14, 40_000, true), plain(15, 3, false), plain(16, 70_000, false))
        val seen = ArrayList<Long>()
        val g = readAll(open(Dribble(cat(*parts.map { member(it) }.toTypedArray()), 1000), onBytes = { seen += it }), 8192)
        assertNull(g.err)
        assertEquals(parts.sumOf { it.size }.toLong(), seen.last())
        assertTrue("strictly increasing", seen.zipWithNext().all { (x, y) -> y > x })
    }
    @Test fun aZeroLengthReadReturnsZeroAndConsumesNothing() {
        val d = plain(17, 100, true)
        val s = open(Dribble(member(d), 4))
        assertEquals(0, s.read(ByteArray(8), 0, 0))
        assertArrayEquals(d, readAll(s, 8192).bytes)
    }
    @Test fun aSmallDestinationBufferAtAnOffsetIsFilledExactly() {
        val d = plain(18, 5000, false)
        val s = open(Dribble(member(d), 9)); val out = ByteArrayOutputStream(); val buf = ByteArray(10) { 0x7f }
        while (true) {
            val r = s.read(buf, 3, 4); if (r < 0) break
            assertTrue(r in 1..4); out.write(buf, 3, r)
            assertTrue("bytes outside [3,7) are untouched", buf[0] == 0x7f.toByte() && buf[1] == 0x7f.toByte() && buf[2] == 0x7f.toByte() && buf[7] == 0x7f.toByte() && buf[9] == 0x7f.toByte())
        }
        assertArrayEquals(d, out.toByteArray())
    }
}
