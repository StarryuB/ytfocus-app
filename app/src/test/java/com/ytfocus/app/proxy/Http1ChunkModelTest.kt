package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

/**
 * Model test for the request-side chunked parser (Http1.readChunked) against a plain oracle: the body is the
 * concatenation of the chunk payloads, whatever the hex case, extension, trailer or read granularity.
 * Reads come from a stream that returns 1 byte (or 1..3 bytes) per read, with a 1-byte buffer, so every CR/LF and
 * every size digit can land on a read boundary. Seeded; no wall clock.
 */
class Http1ChunkModelTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = 0x5EED_C4A2L

    private class Dribble(private val d: ByteArray, private val r: Random?) : InputStream() {
        private var p = 0
        override fun read(): Int = if (p < d.size) d[p++].toInt() and 0xff else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (p >= d.size) return -1
            val n = minOf(len, d.size - p, if (r == null) 1 else 1 + r.nextInt(3))
            System.arraycopy(d, p, b, off, n); p += n; return n
        }
    }
    private fun bytes(s: String) = s.toByteArray(Charsets.ISO_8859_1)
    private fun stream(w: ByteArray, mode: Int, r: Random) = when (mode) {
        0 -> BufferedInputStream(Dribble(w, null), 1)
        1 -> BufferedInputStream(Dribble(w, r), 1 + r.nextInt(4))
        else -> BufferedInputStream(w.inputStream())
    }
    private fun rest(i: BufferedInputStream): String { val o = ByteArrayOutputStream(); while (true) { val b = i.read(); if (b < 0) break; o.write(b) }; return String(o.toByteArray(), Charsets.ISO_8859_1) }

    private class Case(val payload: ByteArray, val wire: ByteArray)
    private fun valid(r: Random, big: Boolean): Case {
        val total = if (big) 70_000 + r.nextInt(5000) else r.nextInt(600)
        val p = ByteArray(total).also { r.nextBytes(it) }
        val o = ByteArrayOutputStream(); var i = 0
        while (i < p.size) {
            val n = 1 + r.nextInt(minOf(p.size - i, if (big) 40_000 else 200))
            var hex = java.lang.Long.toHexString(n.toLong())
            if (r.nextBoolean()) hex = hex.uppercase()
            if (r.nextInt(5) == 0) hex = "0".repeat(1 + r.nextInt(5)) + hex
            val ext = when (r.nextInt(8)) { 0 -> ";a=b"; 1 -> ";q=\"x y\""; 2 -> " ;x"; 3 -> ";"; else -> "" }
            o.write(bytes(hex + ext + "\r\n")); o.write(p, i, n); o.write(bytes("\r\n")); i += n
        }
        o.write(bytes((if (r.nextInt(4) == 0) "0000" else "0") + (if (r.nextInt(5) == 0) ";end=1" else "") + "\r\n"))
        repeat(r.nextInt(4)) { o.write(bytes("X-T$it: v$it\r\n")) }
        o.write(bytes("\r\n"))
        return Case(p, o.toByteArray())
    }

    @Test fun validBodiesDecodeLikeTheOracleAtAnyReadGranularity() {
        val r = Random(seed); val next = "GET /next HTTP/1.1\r\n"; val fails = ArrayList<String>()
        for (i in 0 until 400) {
            val c = valid(r, i % 100 == 99)
            val mode = i % 3
            val inp = stream(c.wire + bytes(next), mode, r)
            try {
                val got = Http1.readChunked(inp)
                if (!got.contentEquals(c.payload)) fails.add("case=$i mode=$mode decoded ${got.size} bytes, oracle ${c.payload.size}")
                else if (rest(inp) != next) fails.add("case=$i mode=$mode bytes after the body were not left intact")
            } catch (e: Throwable) { fails.add("case=$i mode=$mode threw ${e.javaClass.simpleName}: ${e.message}") }
        }
        assertTrue(fails.take(10).joinToString("\n"), fails.isEmpty())
    }

    @Test fun anyStrictPrefixOfAValidBodyIsAnIoExceptionNeverAShortBody() {
        val r = Random(seed + 1); val fails = ArrayList<String>()
        for (i in 0 until 60) {
            val c = valid(r, false)
            for (cut in 0 until c.wire.size) {
                if (fails.size > 10) break
                if (cut % 7 != 0 && cut > 12 && cut < c.wire.size - 12) continue   /* all cuts near both ends, every 7th in the middle */
                try { Http1.readChunked(stream(c.wire.copyOf(cut), i % 3, r)); fails.add("case=$i cut=$cut/${c.wire.size} returned a body") }
                catch (e: IOException) { } catch (e: Throwable) { fails.add("case=$i cut=$cut threw ${e.javaClass.simpleName}") }
            }
        }
        assertTrue(fails.take(10).joinToString("\n"), fails.isEmpty())
    }

    @Test fun malformedSizeLinesAreRefused() {
        val bad = listOf("g", "", "-1", "+1", "0x5", " 5", "\t5", "5x", "1 1", "fffffffffffffffff")
        for (s in bad) for (mode in 0..2) {
            val w = bytes("$s\r\nabc\r\n0\r\n\r\n")
            try { Http1.readChunked(stream(w, mode, Random(1))); fail("size line [$s] mode $mode must be refused") } catch (e: IOException) { }
        }
    }

    /** A lone CR is not a line end and is not part of a size: "1<CR>0" is two bytes that are not a hex number. The parser drops the CR and reads "10" = 16, so a front end that sees chunk 1 and a back end that sees chunk 16 disagree about where the body ends. */
    @Test fun aBareCarriageReturnInsideASizeLineIsRefusedNotSwallowed() {
        val body = "A".repeat(16)
        for (line in listOf("1\r0", "\r1", "1\r;x", "1;e\rx=1")) for (mode in 0..2) {
            val w = bytes("$line\r\n$body\r\n0\r\n\r\n")
            try { val got = String(Http1.readChunked(stream(w, mode, Random(2))), Charsets.ISO_8859_1); fail("[${line.replace("\r", "<CR>")}] mode $mode decoded ${got.length} bytes instead of a refusal") } catch (e: IOException) { }
        }
    }

    @Test fun dataNotFollowedByExactlyCrLfOrLfIsRefused() {
        for (tail in listOf("X\r\n", "\r\r\n", "\rX\r\n", " \r\n")) for (mode in 0..2) {
            val w = bytes("3\r\nabc$tail" + "0\r\n\r\n")
            try { Http1.readChunked(stream(w, mode, Random(3))); fail("tail [${tail.replace("\r", "<CR>")}] mode $mode must be refused") } catch (e: IOException) { }
        }
    }

    @Test fun uppercaseAndLowercaseHexGiveTheSameSize() {
        for (n in listOf(10, 11, 15, 171, 255, 4095, 43981)) {
            val p = ByteArray(n) { 'a'.code.toByte() }
            val h = java.lang.Long.toHexString(n.toLong())
            for (s in listOf(h, h.uppercase())) for (mode in 0..2)
                assertArrayEquals("$s mode $mode", p, Http1.readChunked(stream(bytes("$s\r\n") + p + bytes("\r\n0\r\n\r\n"), mode, Random(4))))
        }
        assertEquals(0xABCDEFL, Http1.chunkSize("abcdef")); assertEquals(0xABCDEFL, Http1.chunkSize("ABCDEF"))
    }
}
