package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** NOT COMPILED, NOT RUN. What a request body charges to BodyBudget: Content-Length 1x (one exact array), chunked 2x per received block (parts, then one joined copy). */
class ChunkedChargeTest {
    @get:org.junit.Rule val proxyStateRule = ProxyStateRule()   /* sets BodyBudget.LIMIT: the rule resets it and carries the deadline */
    private val MiB = 1024 * 1024
    private var old = 0L
    @Before fun up() { BodyBudget.resetForTest(); old = BodyBudget.LIMIT; BodyBudget.LIMIT = 40L * MiB }   /* test-reliability3: reset instead of assumeTrue(idle): a leaked charge from an earlier class must not silently SKIP this class (a skip shows green) */
    @After fun down() { BodyBudget.resetForTest() }

    private fun chunked(vararg parts: ByteArray): BufferedInputStream {
        val o = java.io.ByteArrayOutputStream()
        for (p in parts) { o.write((Integer.toHexString(p.size) + "\r\n").toByteArray()); o.write(p); o.write("\r\n".toByteArray()) }
        o.write("0\r\n\r\n".toByteArray())
        return BufferedInputStream(o.toByteArray().inputStream())
    }
    private fun bytes(n: Int, seed: Int) = ByteArray(n) { ((it * 31 + seed) and 0xff).toByte() }

    @Test fun contentLengthBodyIsChargedOnceAndReadWhole() {
        val body = bytes(3 * MiB, 1); val h = BodyHold()
        try {
            val got = Http1.readRequestBody(listOf("Content-Length: ${body.size}"), BufferedInputStream(body.inputStream()), h)
            assertArrayEquals(body, got)
            assertEquals("charged 1 x the length", body.size.toLong(), BodyBudget.inUse())
        } finally { h.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun chunkedBodyIsChargedTwiceTheChunkAndJoinedInOrder() {
        val a = bytes(100_000, 2); val b = bytes(200_000, 3); val h = BodyHold()
        try {
            val got = Http1.readChunked(chunked(a, b), h)
            assertArrayEquals(a + b, got)
            assertEquals("2 x (100000 + 200000)", 2L * 300_000, BodyBudget.inUse())
        } finally { h.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun twoBigChunkedBodiesAtOnceTheSecondIsRefused() {
        /* 12 MiB chunked charges 24 MiB: one fits in 40 MiB, two do not */
        val first = BodyHold(); val second = BodyHold()
        try {
            Http1.readChunked(chunked(bytes(12 * MiB, 4)), first)
            try { Http1.readChunked(chunked(bytes(12 * MiB, 5)), second); fail("second big chunked body must be refused") } catch (e: Http1.BodyTooLarge) { }
            /* charged per received block: the refused body holds what it had read (at most the 16 MiB that were free), not 24 MiB for its announcement */
            assertTrue("budget never above its limit", BodyBudget.inUse() <= 40L * MiB)
            second.all()
            assertEquals("after the refused body is given back only the first remains", 24L * MiB, BodyBudget.inUse())
        } finally { first.all(); second.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun twoBigContentLengthBodiesAtOnceBothFit() {
        val first = BodyHold(); val second = BodyHold()
        try {
            val a = bytes(12 * MiB, 6); val b = bytes(12 * MiB, 7)
            assertArrayEquals(a, Http1.readRequestBody(listOf("Content-Length: ${a.size}"), BufferedInputStream(a.inputStream()), first))
            assertArrayEquals(b, Http1.readRequestBody(listOf("Content-Length: ${b.size}"), BufferedInputStream(b.inputStream()), second))
            assertEquals(24L * MiB, BodyBudget.inUse())
        } finally { first.all(); second.all() }
    }

    @Test fun manyTinyChunksAndABigOneKeepTheirOrderWithoutAHold() {
        val parts = ArrayList<ByteArray>()
        repeat(300) { parts.add(bytes(1 + it % 7, it)) }
        parts.add(bytes(20_000, 9))
        repeat(50) { parts.add(bytes(3, 100 + it)) }
        val want = parts.fold(ByteArray(0)) { acc, p -> acc + p }
        assertArrayEquals(want, Http1.readChunked(chunked(*parts.toTypedArray())))
    }

    @Test fun aChunkedBodyTruncatedMidChunkReleasesItsCharge() {
        val h = BodyHold()
        val wire = "10000\r\n".toByteArray() + bytes(100, 1)   /* announces 64 KiB, sends 100 bytes */
        try { Http1.readChunked(BufferedInputStream(wire.inputStream()), h); fail() } catch (e: java.io.IOException) { }
        h.all()
        assertEquals(0L, BodyBudget.inUse())
    }
}
