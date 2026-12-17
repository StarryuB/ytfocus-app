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

    /* A budget in absolute milliseconds measures the machine, not the code: this case read 4256 ms against 4000 on a box
       at load 2.05, and 4341 ms against the same budget at load 3.5 - twice, both inside the noise of the threshold.
       Raising the number only moves the next false red. What the case is for is "does not hang and does not blow up
       quadratically", so it now checks two things that mean that: a wide hard cap that only a real hang can cross, and
       the growth ratio between 1 MB and 2 MB, where linear reads about 2 and quadratic about 4. The size a user actually
       types has its own case (twoHundredCharacterKeywordStaysUnder200ms).

       Calibration on this box (kotlinc 2.2.0 harness, real JsonFilter): linear reads 1 MB 3103 ms -> 2 MB 6216 ms, ratio
       2.00 (and 100k 321 ms -> 200k 625 ms, ratio 1.95). A mutant of the same parse that rescans the remainder for every
       position instead of one pass reads 100k 149 ms -> 200k 519 ms, ratio 3.48, and this assertion goes red on it - so
       the ratio has teeth rather than being a number I picked. */
    @Test fun hugeWordKeywordDoesNotThrowOrHang() {
        wordKwWork(1_000_000)                       // warm-up, untimed: let the JIT see the code before measuring
        fun ms(n: Int): Long { val t0 = System.nanoTime(); wordKwWork(n); return (System.nanoTime() - t0) / 1_000_000 }
        val one = ms(1_000_000)
        val two = ms(2_000_000)
        val ratio = if (one < 5) 1.0 else two.toDouble() / one    // below 5 ms the clock is too coarse to judge
        println("HOSTILEKW word kw 1MB ${one}ms, 2MB ${two}ms, ratio $ratio")
        assertTrue("1 MB keyword took ${one}ms, hard cap " + com.ytfocus.app.Slow.ms(15_000) + "ms (this only catches a real hang)", one < com.ytfocus.app.Slow.ms(15_000))
        assertTrue("2 MB keyword took ${two}ms, hard cap " + com.ytfocus.app.Slow.ms(15_000) + "ms", two < com.ytfocus.app.Slow.ms(15_000))
        assertTrue("parse grows ${one}ms -> ${two}ms, ratio $ratio; linear is about 2 and quadratic about 4, want < 3", ratio < 3.0)
    }

    /* The size a person actually types: the keyword box caps a line far below this, so if this is slow the user feels it. */
    @Test fun twoHundredCharacterKeywordStaysUnder200ms() {
        wordKwWork(200)
        timed("word kw 200", 200) { wordKwWork(200) }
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
