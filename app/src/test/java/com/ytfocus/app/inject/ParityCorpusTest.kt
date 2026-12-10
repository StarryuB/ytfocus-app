package com.ytfocus.app.inject

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * Dumps a corpus of (keyword, title, JVM result) to app/build/parity2-corpus.json for tools/fuzz/propcompare.js, which replays it
 * through injection.js. Titles look like real YouTube titles: runs joined the way JsonFilter joins them, RTL with Latin,
 * bidi controls, NFC/NFD Vietnamese, full-width, emoji, 10k characters. Keywords include regex metacharacters.
 */
class ParityCorpusTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261207L)
    private fun <T> pick(l: List<T>) = l[rnd.nextInt(l.size)]
    private val kws = listOf("=game !nba", "game !nba", "=game !=nba", "tin tuc", "=tin tuc", "^tin tuc", "a.b*c", "=a.b*c", "(x)", "=(x)", "[", "=[", "\\d+", "=\\d+", "$^", "game|nba", ".*", "?", "+", "=.", "^.", "!", "=!", "= game", "game !", "! nba", "nhạc !=remix", "=الله", "שלום", "=שלום !x", "ｇａｍｅ", "=ＧＡＭＥ", "🎮", "=🎮", "C++", "=c++", "#shorts", "=#shorts", "q&a", "=q&a", "1/2", "=1/2", "\\", "=\\", "a\\b", "{2}", "=a{2}", "^$", "=^$", "(?i)game", "=(?i)game", "\\p{L}", "=\\p{L}")
    private val parts = listOf("game", "GAME", "NBA", "nba", "tin tức", "tin tuc", "TIN TỨC", "Tin Tưc", "nhạc", "remix", "a.b*c", "aXbc", "(x)", "x", "[", "123", "\\d+", "$^", "game|nba", "C++", "c++", "#Shorts", "q&a", "Q&A", "1/2", "a\\b", "aa", "a{2}", "(?i)game", "\\p{L}",
        "الله أكبر", "مرحبا game", "שלום עולם", "שלום x", "\u202Egame\u202C", "\u200Fgame", "\u2066nba\u2069", "ＧＡＭＥ", "ｇａｍｅ", "ｎｂａ", "🎮", "🎮game🎮", "👨\u200D👩\u200D👧", "game\uFE0F", "한국어 game", "ไทย game", "İstanbul", "ISTANBUL", "ǅ", "ß", "ﬁ", "Ⅷ", "①", "ǆ")
    private fun vi(s: String) = Normalizer.normalize(s, if (rnd.nextBoolean()) Normalizer.Form.NFD else Normalizer.Form.NFC)
    private fun title(): String {
        val sep = pick(listOf(" ", " ", " ", ", ", " - ", "|", "", "\u00A0", " \u200B"))
        val n = 1 + rnd.nextInt(6)
        val body = (0 until n).joinToString(sep) { vi(pick(parts)) }
        return when (rnd.nextInt(8)) {
            0 -> body + " " + body                 // two runs joined by a space as collectText does
            1 -> "$body 4:20 • 1.2M views"          // text next to accessibility-ish fragments
            2 -> body + " ".repeat(rnd.nextInt(5))
            else -> body
        }
    }
    private fun esc(s: String) = buildString { append('"'); for (c in s) when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c in ' '..'~' -> append(c); else -> append("\\u%04x".format(c.code)) }; append('"') }

    @Test fun dump() {
        val sb = StringBuilder("["); var n = 0; var hits = 0; var blanks = 0
        fun add(k: String, t: String) {
            val kw = JsonFilter.Kw(k).takeIf { it.phrase.isNotEmpty() }
            val r = if (kw == null) -1 else if (kw.matches(JsonFilter.norm(t))) 1 else 0
            if (r == 1) hits++; if (r == -1) blanks++
            if (n++ > 0) sb.append(','); sb.append('[').append(esc(k)).append(',').append(esc(t)).append(',').append(r).append(']')
        }
        for (i in 0 until 40000) add(pick(kws), title())
        for (k in kws) for (rep in 0 until 3) {
            val big = StringBuilder(); while (big.length < 10_000) big.append(vi(pick(parts))).append(' ')
            add(k, big.toString()); add(k, big.toString() + k.trimStart('=', '^'))
        }
        File("build/parity2-corpus.json").writeText(sb.append("]").toString())
        println("PARITY2 pairs=$n hit=$hits blank-keyword=$blanks")
        assertTrue(n > 0)
    }
}
