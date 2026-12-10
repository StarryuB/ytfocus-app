package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** A chunked request body is charged to BodyBudget for the bytes that arrived (2 x, held twice at the end), not for the size the chunk header announces. */
class ChunkChargeLateTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* ProcessStateRulePinTest; it applies the deadline rule too */
    private val MiB = 1024 * 1024
    private var old = 0L
    @Before fun up() { old = BodyBudget.LIMIT; assertEquals("budget idle at start (an earlier test leaked a charge)", 0L, BodyBudget.inUse()); BodyBudget.LIMIT = 40L * MiB }
    @After fun down() { BodyBudget.LIMIT = old }

    private fun wire(announced: String, sent: Int) = BufferedInputStream(((announced + "\r\n").toByteArray() + ByteArray(sent) { 7 }).inputStream())

    @Test fun anAnnouncedChunkThatNeverArrivesChargesOnlyOneBlock() {
        val h = BodyHold()
        var during = -1L
        try { Http1.readChunked(wire("100000", 1000), h); fail("truncated body must fail") } catch (e: java.io.IOException) { during = BodyBudget.inUse() } finally { h.all() }
        assertTrue("announced 1 MiB, 1000 bytes sent: charge must be at most one 64 KiB block twice, was $during", during in 0..(2L * 64 * 1024))
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun anAnnouncementBiggerThanTheFreeBudgetIsNotRefusedBeforeTheBytesArrive() {
        val other = BodyHold(); val h = BodyHold()
        try {
            assertTrue(other.take(30L * MiB))   /* 10 MiB free */
            try { Http1.readChunked(wire("800000", 1000), h); fail("truncated body must fail") }   /* announces 8 MiB (16 MiB charged under the old rule) */
            catch (e: Http1.BodyTooLarge) { fail("refused on the announcement, before any byte beyond the first block arrived") }
            catch (e: java.io.IOException) { }
        } finally { h.all(); other.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun aBodyThatReallyOutgrowsTheBudgetIsRefusedWhenTheBytesPass_regression() {
        val other = BodyHold(); val h = BodyHold()
        try {
            assertTrue(other.take(30L * MiB))   /* 10 MiB free: 5 MiB of body fit (2 x), 8 MiB do not */
            val body = ByteArray(8 * MiB) { 1 }
            val wire = BufferedInputStream(("800000\r\n".toByteArray() + body + "\r\n0\r\n\r\n".toByteArray()).inputStream())
            try { Http1.readChunked(wire, h); fail("8 MiB chunked body does not fit the free 10 MiB at 2 x") } catch (e: Http1.BodyTooLarge) { }
        } finally { h.all(); other.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun contentIsIntactAcrossBlocks_regression() {
        val body = ByteArray(300_000) { (it * 31 + 5).toByte() }
        val h = BodyHold()
        try {
            val w = BufferedInputStream(("493e0\r\n".toByteArray() + body + "\r\n0\r\n\r\n".toByteArray()).inputStream())
            assertArrayEquals(body, Http1.readChunked(w, h))
            assertEquals(2L * body.size, BodyBudget.inUse())
        } finally { h.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
}
