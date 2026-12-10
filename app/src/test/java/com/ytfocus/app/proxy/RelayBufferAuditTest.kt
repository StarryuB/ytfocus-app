package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Heap held by request bodies, from the constants. Pure. NOT COMPILED, NOT RUN.
 * Source facts (Http1.kt): readRequestBody charges BodyBudget with ONE times the body length (hold.take(len)), but readN fills a ByteArrayOutputStream that starts at
 * min(total, 64 KiB) and doubles, then toByteArray() copies it. A body just over a power of two is held as old capacity + new capacity (1.5 x cap) and then as cap + copy (cap + len),
 * both about 3 x len. The 256 MiB heap and the 40% bar are the same ones MemCeilingTest uses (the heap is an assumption: no largeHeap in the manifest).
 */
class RelayBufferAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    private val heap = 256 * MiB

    /** Peak bytes the reader holds for a body of [len] (len above 64 KiB): the buffer grows by doubling from 64 KiB, then the copy. */
    private fun peakOf(len: Long): Long {
        var cap = 64L * 1024
        var peak = cap
        while (cap < len) { val next = cap * 2; peak = maxOf(peak, cap + next); cap = next }
        return maxOf(peak, cap + len)
    }
    private fun worstRatio(): Double {
        var worst = 1.0
        var p = 64L * 1024
        while (p < Http1.MAX_CHUNKED) { val len = p + 1; worst = maxOf(worst, peakOf(len).toDouble() / len); p *= 2 }
        return worst
    }

    @Test fun theGrowingReaderWouldHoldAboutThreeTimesTheLength() {
        /* the old shape (still used when no budget is charged): kept as the reason for the exact array */
        assertEquals(3.0, worstRatio(), 0.01)
        assertEquals("exact power of two: 2 x", 32 * MiB, peakOf(Http1.MAX_CHUNKED))
    }

    @Test fun requestBodiesFillingTheBudgetStayUnder40PercentOfTheHeapWithTailsAndTunnelBuffers() {
        /* charged: at most BodyBudget.LIMIT at once (bodies over SMALL_BODY are refused by take() beyond it; SMALL_BODY ones are forced but are 32 KiB at most) */
        val uploads = BodyBudget.LIMIT * CHARGED_COPIES   /* content-length: one exact array; chunked: charged 2 x the chunk for the parts and the joined copy */
        /* TailBudget is a separate budget; Tunnel copies with a 32 KiB buffer per direction, MAX_TUNNELS tunnels (assumed one buffer per direction) */
        val tunnels = SLOWGUARD_TUNNELS * 2 * 32L * 1024
        val total = uploads + TailBudget.LIMIT + tunnels
        assertTrue("upload peak ${uploads / MiB} MiB + tails ${TailBudget.LIMIT / MiB} MiB + tunnels ${tunnels / MiB} MiB = ${total / MiB} MiB, over 40% of 256 MiB", total <= heap * 40 / 100)
    }

    @Test fun theChargeModelIsTheOneInTheSource() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt")
        assertTrue(s.contains("hold.take(len)"))
        assertTrue("charged body is read into an exact array", s.contains("readN(inp,len,dl,exact=hold!=null)"))
        assertTrue("chunked: charged twice", s.contains("hold.take(2*blk)"))
        assertTrue(s.contains("ByteArrayOutputStream(minOf(total,64*1024))"))
        assertEquals(128, SLOWGUARD_TUNNELS.toInt())
    }

    private val CHARGED_COPIES = 1L
    private val SLOWGUARD_TUNNELS = MAX_TUNNELS.toLong()
}
