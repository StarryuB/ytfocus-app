package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Heap ceiling of the buffering paths, computed from the constants. Pure. UNRUN.
 * Model (read from Http1.kt): BodyBudget.LIMIT bounds the shared budget, but a flow that is the only holder is always admitted (takeOrAlone),
 * so one lone body can be charged FACTOR x size + raw size (FACTOR = 8: decoded bytes, its String, the rewritten String, its bytes).
 * TailBudget is separate. The JSON object tree (org.json, about 4x the text per the fuzz-json run, NOT measured here) IS charged: JSON_MEM_FACTOR 12 = 8 + 4 for the tree.
 */
class MemCeilingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    private fun loneBody(maxRewrite: Long, factor: Long) = factor * maxRewrite + maxRewrite
    private fun structuredCeiling(limit: Long, tail: Long, maxRewrite: Long, factor: Long) = maxOf(limit, loneBody(maxRewrite, factor)) + tail

    @Test fun structuredCeilingIsUnder40PercentOfA256MbHeap() {
        val c = structuredCeiling(BodyBudget.LIMIT, TailBudget.LIMIT, Http1.MAX_REWRITE.toLong(), 8)
        assertEquals("54 MiB lone body + 16 MiB tails (mem5: MAX_REWRITE 6 MiB)", 70 * MiB, c)
        assertTrue("ceiling ${c / MiB} MiB over 40% of 256 MiB", c <= 256 * MiB * 40 / 100)
    }

    @Test fun theChargeFactorInTheSourceIsTheOneThisModelUses() {
        val src = File("src/main/java/com/ytfocus/app/proxy/Http1.kt").readText()
        assertTrue("plain charge moved: update the ceiling model", src.contains("hold.takeOrAlone(plainCharge(wantsJson, it.size, it === rawBody))"))
        assertEquals(8L, Http1.HTML_MEM_FACTOR); assertEquals(12L, Http1.JSON_MEM_FACTOR)
    }

    @Test fun loneJsonBodyWithItsTreeIsUnder40PercentOfA256MbHeap() {
        /* ytf-mem3: JSON is held up to MAX_REWRITE_JSON (mem4: 4 MiB, was 6), charged 12x + the raw copy; a lone body is always admitted: 13 x 4 = 52 MiB, + 16 MiB tails */
        val lone = loneBody(Http1.MAX_REWRITE_JSON.toLong(), Http1.JSON_MEM_FACTOR) + TailBudget.LIMIT
        assertEquals(68 * MiB, lone)
        assertTrue("lone JSON ceiling ${lone / MiB} MiB over 40% of 256 MiB", lone <= 256 * MiB * 40 / 100)
        assertTrue(Http1.MAX_REWRITE_JSON < Http1.MAX_REWRITE)
    }

    @Test fun theLargestLoneBodyIsNowHtmlAndSmallBodiesForceAtMost32KiB() {
        /* ytf-mem5: JSON 68 MiB < HTML 70 MiB (was 88 before mem5), so the lone ceiling is HTML 70 MiB */
        val html = loneBody(Http1.MAX_REWRITE.toLong(), Http1.HTML_MEM_FACTOR) + TailBudget.LIMIT
        val json = loneBody(Http1.MAX_REWRITE_JSON.toLong(), Http1.JSON_MEM_FACTOR) + TailBudget.LIMIT
        assertEquals(70 * MiB, html); assertEquals(68 * MiB, json); assertTrue(html > json)
        assertEquals(32L * 1024, Http1.SMALL_BODY)
    }

    @Test fun raisingTheCapsBreaksTheCeiling() {
        /* the pin has teeth: 12 MiB bodies would not fit under 40% of 256 MiB */
        assertTrue(structuredCeiling(40 * MiB, 16 * MiB, 12 * MiB, 8) > 256 * MiB * 40 / 100)
    }
}
