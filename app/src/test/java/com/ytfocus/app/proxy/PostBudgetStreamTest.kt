package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** A Content-Length POST between SMALL_BODY and STREAM_REQ_MIN streams when the shared budget has no room, instead of a 413. NOT COMPILED, NOT RUN. */
class PostBudgetStreamTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    @After fun reset() { HeapCap.resetForTest(); BodyBudget.resetForTest() }

    @Test fun fitsFollowsTheLimitAndTheAloneRule() {
        HeapCap.maxMemory = { 128 * MiB }; BodyBudget.resetForTest(); HeapCap.maxMemory = { 128 * MiB }
        assertTrue("nobody holds: fits", BodyBudget.fits(512 * 1024))
        val other = BodyHold(); assertTrue(other.take(BodyBudget.limit() - 100 * 1024))
        try {
            assertFalse("512 KiB does not fit beside a nearly full budget", BodyBudget.fits(512 * 1024))
            assertTrue("a small one still fits", BodyBudget.fits(50 * 1024))
        } finally { other.all() }
        assertEquals(0L, BodyBudget.inUse())
    }

    @Test fun seededNeverStreamsWhenThereIsRoomAndNeverBuffersWhenThereIsNone() {
        for (seed in 1L..2000L) {
            val r = java.util.Random(seed)
            val heap = (32 + r.nextInt(500)).toLong() * MiB   /* drawn once: a fresh random heap per limit() call made room, take and fits() disagree */
            HeapCap.maxMemory = { heap }; BodyBudget.resetForTest()
            val held = BodyHold(); val room = BodyBudget.limit()
            val take = (r.nextDouble() * room).toLong(); if (take > 0) held.take(take)
            val len = 32 * 1024L + 1 + r.nextInt(1 * 1024 * 1024 - 32 * 1024)
            val stream = len > Http1.SMALL_BODY && !BodyBudget.fits(len)
            if (take + len <= room) assertFalse("seed $seed", stream) else if (take > 0) assertTrue("seed $seed", stream)
            held.all()
        }
    }

    @Test fun theRelayDecidesStreamingBeforeItReadsTheBody() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt")
        assertTrue(s.contains("valstreamReq=reqLen>STREAM_REQ_MIN||(reqLen>SMALL_BODY&&!BodyBudget.fits(reqLen))"))
    }
}
