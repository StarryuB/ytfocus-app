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

    /* The same work the timed case does, so the warm-up exercises exactly the code the measurement times. */
    private fun wordKwWork(n: Int) {
        val k = "x".repeat(n)
        val kw = JsonFilter.Kw("=$k")
        assertTrue(kw.matches(JsonFilter.norm(k)))
        assertFalse(kw.matches(JsonFilter.norm("hello x world")))
        assertTrue(JsonFilter.Kw("a !=$k").matches(JsonFilter.norm("a b")))
        assertFalse(JsonFilter.Kw("a !=$k").matches(JsonFilter.norm("a $k")))
    }

    /* The signal that the matcher did not get slower: a keyword of a length a person could really type (200 characters
       covers the longest entry the shipped filter list carries) must finish far below the pathological budget. Without
       this case, raising the budget above would also hide a real slowdown of the matcher. */
    @Test fun aRealisticKeywordIsFast() {
        wordKwWork(200)
        timed("realistic kw 200", 200) { wordKwWork(200) }
    }

    @Test fun hugeWordKeywordDoesNotThrowOrHang() {
        /* Warm-up, untimed: the point of this case is "does not hang", and a cold first pass under a full-suite run measured
           4129 ms against a 4000 ms budget while the same work measures ~3.0 s once the JIT has seen it. Warming up removes
           the JIT noise without moving the budget. */
        wordKwWork(1_000_000)
        /* the budget is for pathological input (a megabyte of one character), not for a real keyword: the realistic
           budget is the second assertion, aRealisticKeywordIsFast. 4000 -> 6000 on 2026-12-17 because a full-suite run
           on the CI box measured 4277 ms while the same case alone measures ~3.0 s. */
        for (n in intArrayOf(1_000, 100_000, 1_000_000)) {
            timed("word kw $n", 6000) { wordKwWork(n) }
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
            /* The mark run gives this keyword accents of its own, so since the owner's rule of 2026-12-17 (an accented
               keyword matches its own accents only) it no longer matches a bare "a"; what this test is for is that the
               parse stays fast and does not throw. Re-pinned here, with the rule named. */
            assertFalse(kw.matches("a"))
        }
    }

    @Test fun markerCompositionStillWorksAroundShortMarks() {
        // U+0338 after "=" composes to a not-equal sign under NFKC: it must stay a plain keyword, not word mode
        assertEquals(0, JsonFilter.Kw("=\u0338foo").mode)
        assertEquals(1, JsonFilter.Kw("\uFF1Dfoo").mode)
    }
}
