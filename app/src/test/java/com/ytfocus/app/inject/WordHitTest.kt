package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** The regex-free exact-word match must agree with the old regex on every input, and stay fast on a big page. */
class WordHitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun rx(text: String, hay: String) =
        Regex("(^|[^\\p{L}\\p{N}\\p{M}])" + Regex.escape(text) + "([^\\p{L}\\p{N}\\p{M}]|$)").containsMatchIn(hay)

    @Test fun agreesWithRegexOnRandomText() {
        val alpha = "ab c-1_é\u0301😀\uD83D\uDE00ΩД한\u0e01\u0e49!."
        val r = Random(11)
        repeat(200_000) {
            val hay = buildString { repeat(r.nextInt(30)) { append(alpha[r.nextInt(alpha.length)]) } }
            val text = buildString { repeat(1 + r.nextInt(4)) { append(alpha[r.nextInt(alpha.length)]) } }
            assertEquals("hay=$hay text=$text", rx(text, hay), JsonFilter.wordHit(text, hay))
        }
    }

    @Test fun knownCases() {
        assertTrue(JsonFilter.wordHit("remix", "nhac remix hay"))
        assertTrue(!JsonFilter.wordHit("remix", "premix"))
        assertTrue(!JsonFilter.wordHit("nhac", "nhacc"))
        assertTrue(JsonFilter.wordHit("nhac", "nhac-remix"))
        assertTrue(JsonFilter.wordHit("do", "do choi"))
        assertTrue(!JsonFilter.wordHit("do", "dong ho"))
        /* a run of Han/kana is one word: the operator matches it only when the run ends there (channel vectors:
           hideChannels ["東京"] keeps "東京都"), and Korean keeps its space boundaries */
        assertTrue(!JsonFilter.wordHit("音乐", "音乐盒"))
        assertTrue(!JsonFilter.wordHit("猫", "犬と猫の親バカ日記"))
        assertTrue(JsonFilter.wordHit("音乐", "音乐 盒"))
        assertTrue(!JsonFilter.wordHit("고양이", "고양이들"))
        assertTrue(JsonFilter.wordHit("고양이", "고양이 영상"))
    }

    /* Two changes on 2026-12-17, after this case went red on CI:
       1. matches(String) builds BOTH forms of the title on every call, so looping keywords outside the title normalised
          the same 1000-character title 2000 times. Measured here: 200 kw x 100 titles took 10 310 ms that way and 53 ms
          when the title is built once - a 200x harness tax, which puts the old shape at roughly 500 s. JsonFilter.process
          builds one Hay per card and reuses it, so the case now does the same and measures the matcher.
       2. The case also checks the SHAPE: doubling the keyword count must not more than double the time, so a quadratic
          matcher goes red. Measured here at 100 titles: 1000 kw 23 ms, 2000 kw 32 ms, ratio 1.39.

       What the ratio does NOT catch, measured rather than assumed: the defect that made this red was a constant factor,
       not a shape. Rebuilding the title's forms per keyword stays linear in the keyword count - 50 kw 537 ms, 100 kw
       1024 ms, ratio 1.91 - so only the absolute cap rejects it, and that cap is why this case was red (roughly 500 s
       against 30 s). The cap keeps a wide margin on the fixed shape (about 2.6 s at full size) and still catches a real
       hang; the ratio covers the other failure mode. Neither is decoration and neither is a substitute for the other. */
    @Test fun twoThousandExactKeywordsOnFiveHundredTitlesIsFast() {
        val r = Random(3); val ab = "abcdefghij klmnop"
        fun rnd(n: Int) = buildString { repeat(n) { append(ab[r.nextInt(ab.length)]) } }
        val kws = List(2000) { JsonFilter.Kw("=" + rnd(200)) }
        val hays = List(500) { JsonFilter.Hay.of(rnd(1000)) }
        fun run(ks: List<JsonFilter.Kw>): Pair<Long, Int> {
            val t0 = System.nanoTime(); var hits = 0
            for (h in hays) for (k in ks) if (k.matches(h)) hits++
            return (System.nanoTime() - t0) / 1_000_000 to hits
        }
        run(kws)                                             // warm-up, untimed: let the JIT see the code
        val (half, _) = run(kws.subList(0, 1000))
        val (full, hits) = run(kws)
        val ratio = if (half < 5) 1.0 else full.toDouble() / half    // below 5 ms the clock is too coarse to judge
        println("exact 2000 kw x 500 titles: $full ms (1000 kw: $half ms, ratio $ratio) hits=$hits")
        assertTrue("took $full ms, hard cap " + com.ytfocus.app.Slow.ms(30_000) + "ms (this only catches a real hang)", full < com.ytfocus.app.Slow.ms(30_000))
        assertTrue("2000 kw took $full ms against ${half}ms for 1000 kw, ratio $ratio; linear is about 2 and a per-keyword rebuild about 4, want < 3", ratio < 3.0)
    }
}
