package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Invariant: an origin socket goes back to the pool only when its answer was read to the exact end and no byte is left behind it.
 * The body readers are driven the way relayImpl drives them (read to -1, originAlive cleared by a cut trailer, mayPool at the end) over
 * generated answers; the expected result comes from how the bytes were generated, not from the parser.
 */
class Http1PoolModelTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun b(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    private class Out(val complete: Boolean, val pooled: Boolean)
    private fun drive(wire: ByteArray, chunked: Boolean, len: Long, bufSize: Int): Out {
        val bis = BufferedInputStream(ByteArrayInputStream(wire), bufSize)
        var alive = true
        val ci = if (chunked) Http1.ChunkedIn(bis) { alive = false } else null
        val src: java.io.InputStream = ci ?: Http1.LimitedIn(bis, len)
        val tmp = ByteArray(97)
        val complete = try { while (src.read(tmp) != -1) { }; true } catch (e: IOException) { false }
        return Out(complete, complete && Http1.mayPool(alive, ci?.eofAtEnd == true, bis.available()))
    }

    private enum class End { NORMAL, EOF_AFTER_ZERO, TRAILER_FLOOD, CUT_IN_CHUNK, CUT_IN_SIZE }

    @Test fun mayPoolNeedsEveryConditionAtOnce() {
        assertTrue(Http1.mayPool(true, false, 0))
        assertFalse(Http1.mayPool(false, false, 0)); assertFalse(Http1.mayPool(true, true, 0)); assertFalse(Http1.mayPool(true, false, 1)); assertFalse(Http1.mayPool(true, false, 4096))
    }

    @Test fun contentLengthAnswersArePooledOnlyWhenExactAndClean() {
        val r = Random(0x900D); val fails = ArrayList<String>()
        repeat(1500) { i ->
            val n = r.nextInt(400); val payload = ByteArray(n).also { r.nextBytes(it) }
            val short = r.nextInt(4) == 0; val stray = if (r.nextInt(3) == 0) 1 + r.nextInt(4) else 0
            val declared = if (short) n + 1 + r.nextInt(5) else n
            val wire = payload + ByteArray(stray) { '\r'.code.toByte() }
            val o = drive(wire, false, declared.toLong(), 1 + r.nextInt(300))
            /* the wire holds n + stray bytes and the reader cannot tell the stray ones from body: complete when they cover the declared
               length, pooled only when they match it exactly (a leftover byte must not be pooled, a shortfall is not complete) */
            val wantComplete = n + stray >= declared; val wantPooled = n + stray == declared
            if (o.complete != wantComplete || o.pooled != wantPooled) fails.add("case=$i n=$n declared=$declared stray=$stray complete=${o.complete} pooled=${o.pooled}")
        }
        assertTrue(fails.take(8).joinToString("\n"), fails.isEmpty())
    }

    @Test fun chunkedAnswersArePooledOnlyWhenTheLastChunkAndTrailersWereReadAndNothingFollows() {
        val r = Random(0x0C0DE); val fails = ArrayList<String>()
        repeat(1200) { i ->
            val end = End.values()[r.nextInt(End.values().size)]
            val stray = if (end == End.NORMAL && r.nextInt(3) == 0) 1 + r.nextInt(5) else 0
            val o = ByteArrayOutputStream()
            repeat(r.nextInt(5)) { val n = 1 + r.nextInt(300); o.write(b(Integer.toHexString(n) + (if (r.nextInt(5) == 0) ";x=1" else "") + "\r\n")); o.write(ByteArray(n) { 'a'.code.toByte() }); o.write(b("\r\n")) }
            when (end) {
                End.NORMAL -> { o.write(b("0\r\n")); repeat(r.nextInt(4)) { o.write(b("X-T$it: v\r\n")) }; o.write(b("\r\n")); repeat(stray) { o.write('Z'.code) } }
                End.EOF_AFTER_ZERO -> o.write(b("0\r\n"))
                End.TRAILER_FLOOD -> { o.write(b("0\r\n")); repeat(6) { o.write(b("X-F$it: " + "v".repeat(60_000) + "\r\n")) }; o.write(b("\r\n")) }
                End.CUT_IN_CHUNK -> { o.write(b("40\r\n")); o.write(ByteArray(1 + r.nextInt(60)) { 'b'.code.toByte() }) }
                End.CUT_IN_SIZE -> o.write(b("1")); 
            }
            val out = drive(o.toByteArray(), true, 0, 1 + r.nextInt(300))
            val wantComplete = end != End.CUT_IN_CHUNK && end != End.CUT_IN_SIZE
            val wantPooled = end == End.NORMAL && stray == 0
            if (out.complete != wantComplete || out.pooled != wantPooled) fails.add("case=$i end=$end stray=$stray complete=${out.complete} pooled=${out.pooled}")
        }
        assertTrue(fails.take(8).joinToString("\n"), fails.isEmpty())
    }

    @Test fun aTrailerLongerThanTheCapEndsTheAnswerButNeverPoolsTheSocket() {
        val w = b("3\r\nabc\r\n0\r\n") + b((0 until 6).joinToString("") { "X-F$it: " + "v".repeat(60_000) + "\r\n" } + "\r\n")
        assertTrue(w.size > Http1.TRAILER_CAP)
        val o = drive(w, true, 0, 8192)
        assertTrue(o.complete); assertFalse(o.pooled)
    }
    @Test fun zeroThenEofIsACompleteBodyOnADeadSocket() {
        val bis = BufferedInputStream(ByteArrayInputStream(b("3\r\nabc\r\n0\r\n")))
        val ci = Http1.ChunkedIn(bis); while (ci.read(ByteArray(10)) != -1) { }
        assertTrue(ci.eofAtEnd); assertFalse(Http1.mayPool(true, ci.eofAtEnd, bis.available()))
    }
}
