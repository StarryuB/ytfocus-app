package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hostile and huge keyword input (mirror of tools/fuzz/kwfuzz.js): no throw, bounded time. */
class HostileKwTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun <T> timed(label: String, budgetMs: Long, f: () -> T): T {
        val t = System.nanoTime()
        val r = f()
        val ms = (System.nanoTime() - t) / 1_000_000
        println("HOSTILEKW $label ${ms}ms (budget $budgetMs)")
        assertTrue("$label took ${ms}ms, budget $budgetMs", ms <= com.ytfocus.app.Slow.ms(budgetMs))
        return r
    }

    @Test fun hugeWordKeywordDoesNotThrowOrHang() {
        for (n in intArrayOf(1_000, 100_000, 1_000_000)) {
            val k = "x".repeat(n)
            timed("word kw $n", 4000) {
                val kw = JsonFilter.Kw("=$k")
                assertTrue(kw.matches(JsonFilter.norm(k)))
                assertFalse(kw.matches(JsonFilter.norm("hello x world")))
                assertTrue(JsonFilter.Kw("a !=$k").matches(JsonFilter.norm("a b")))
                assertFalse(JsonFilter.Kw("a !=$k").matches(JsonFilter.norm("a $k")))
            }
        }
    }

    @Test fun normOfLongAlternatingMarkRunIsFast() {
        val s = "a" + "\u0301\u0323".repeat(40_000)
        val out = timed("norm 80k alternating marks", 500) { JsonFilter.norm(s) }
        assertEquals("a", out)
    }

    @Test fun normOfOneMillionMarksIsFast() {
        val s = "a" + "\u0301\u0323".repeat(500_000)
        val out = timed("norm 1M alternating marks", 3000) { JsonFilter.norm(s) }
        assertEquals("a", out)
    }

    @Test fun wordBoundariesAroundAstralAndLoneSurrogates() {
        val kw = JsonFilter.Kw("=中")
        assertTrue(kw.matches("\uD83D\uDE00中\uD83D\uDE00"))
        assertTrue(kw.matches("x\uDE00中"))
        assertFalse(kw.matches("a中"))
        assertFalse(kw.matches("中b"))
        assertTrue(kw.matches("中"))
    }

    @Test fun keywordLineWithLongMarkRunParsesFast() {
        val run = "\u0301\u0323".repeat(50_000)
        for (pre in listOf("", "=", "^", "x !", "x !=")) {
            val kw = timed("parse '$pre'+a+100k marks", 500) { JsonFilter.Kw(pre + "a" + run) }
            assertTrue(kw.matches("a") || pre.startsWith("x"))
        }
    }

    @Test fun markerCompositionStillWorksAroundShortMarks() {
        // U+0338 after "=" composes to a not-equal sign under NFKC: it must stay a plain keyword, not word mode
        assertEquals(0, JsonFilter.Kw("=\u0338foo").mode)
        assertEquals(1, JsonFilter.Kw("\uFF1Dfoo").mode)
    }
}
