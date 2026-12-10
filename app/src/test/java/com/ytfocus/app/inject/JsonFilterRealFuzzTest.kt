package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer
import java.util.Locale
import java.util.Random

/** JsonFilter on real titles/channels (src/test/resources/real-titles.json: English, German and Vietnamese cards from real
 *  ytInitialData) wrapped as videoWithContextRenderer, with mutations. Oracle: NFC + lowercase substring. lane data-fuzz. */
class JsonFilterRealFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val cards: List<Pair<String, String>> = run {
        val t = javaClass.getResourceAsStream("/real-titles.json")!!.readBytes().toString(Charsets.UTF_8)
        val a = JSONObject(t).getJSONArray("cards")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("title") to o.getString("channel") } }
    }
    private fun orc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(Locale.ROOT)
    /** The engine folds accents (so "lap trinh" finds "lập trình"): marks stripped, đ -> d. */
    private fun fold(s: String) = Normalizer.normalize(orc(s), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    private fun card(title: String, ch: String) =
        """{"videoWithContextRenderer":{"headline":{"runs":[{"text":${JSONObject.quote(title)}}]},"shortBylineText":{"runs":[{"text":${JSONObject.quote(ch)}}]}}}"""
    private fun doc(items: List<String>) = """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[${items.joinToString(",")}]}}]}}}}}"""
    private fun survivors(out: String): List<String> {
        val res = ArrayList<String>()
        fun walk(o: Any?) { when (o) {
            is JSONObject -> { o.optJSONObject("videoWithContextRenderer")?.optJSONObject("headline")?.optJSONArray("runs")?.optJSONObject(0)?.let { if (it.has("text") && !it.isNull("text")) res.add(it.getString("text")) }; for (k in o.keys()) walk(o.opt(k)) }
            is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i))
        } }
        walk(JSONObject(out)); return res
    }
    private fun filter(kws: List<String>, items: List<String>): String { FilterConfig.update(Config(keywords = kws)); return JsonFilter.process(doc(items)) }

    @Test fun vietnameseKeywordNfcAndNfdHideTheSameCards() {
        val kw = "lập trình"
        val base = cards.map { card(it.first, it.second) }
        val want = cards.filter { orc(it.first).contains(orc(kw)) || orc(it.second).contains(orc(kw)) }.map { it.first }.toSet()
        assertTrue("fixture has Vietnamese programming cards", want.size >= 5)
        for (k in listOf(Normalizer.normalize(kw, Normalizer.Form.NFC), Normalizer.normalize(kw, Normalizer.Form.NFD), kw.uppercase(Locale.ROOT), Normalizer.normalize(kw.uppercase(Locale.ROOT), Normalizer.Form.NFD))) {
            val kept = survivors(filter(listOf(k), base)).toSet()
            val hidden = cards.map { it.first }.toSet() - kept
            assertEquals("keyword form " + k.map { it.code.toString(16) }, want, hidden)
        }
    }
    @Test fun nfdAndUppercaseTitlesStillMatchNfcKeyword() {
        val kw = "lập trình"
        val want = cards.filter { orc(it.first).contains(orc(kw)) || orc(it.second).contains(orc(kw)) }
        for (f in listOf(Normalizer.Form.NFD)) {
            val items = cards.map { card(Normalizer.normalize(it.first, f), Normalizer.normalize(it.second, f)) }
            val kept = survivors(filter(listOf(kw), items)).map { orc(it) }.toSet()
            for (c in want) assertFalse("leak in $f: " + c.first, kept.contains(orc(c.first)))
            for (c in cards - want.toSet()) assertTrue("over-hide in $f: " + c.first, kept.contains(orc(c.first)))
        }
        val up = cards.map { card(it.first.uppercase(Locale.ROOT), it.second) }
        assertEquals(want.size, cards.size - survivors(filter(listOf(kw), up)).size)
    }
    @Test fun hideSetEqualsFoldedOracleAndStrictOverHideIsPinned() {
        val strictOver = ArrayList<String>()
        var total = 0
        for (kw in listOf("kotlin", "rust", "minecraft", "lofi", "pasta", "python")) {
            val want = cards.filter { fold(it.first).contains(fold(kw)) || fold(it.second).contains(fold(kw)) }.map { it.first }.toSet()
            val hidden = cards.map { it.first }.toSet() - survivors(filter(listOf(kw), cards.map { card(it.first, it.second) })).toSet()
            assertEquals(kw, want, hidden)
            total += hidden.size
            strictOver += cards.filter { it.first in hidden && !orc(it.first).contains(kw) && !orc(it.second).contains(kw) }.map { kw + " -> " + it.first }
        }
        println("accent-fold over-hides vs strict match: " + strictOver.size + " of " + total + " hides: " + strictOver)
        assertTrue("known accent-fold over-hide (Rüstung for rust)", strictOver.any { it.startsWith("rust -> ") && it.contains("AUSR") })
    }
    @Test fun mutationsNeverCrashAndNeverChangeSurvivorVerdicts() {
        val rnd = Random(42)
        val kw = "lập trình"
        repeat(300) {
            val items = ArrayList<String>()
            for ((t, c) in cards) {
                when (rnd.nextInt(8)) {
                    0 -> {}                                                     /* deleted */
                    1 -> { items.add(card(t, c)); items.add(card(t, c)) }       /* duplicated */
                    2 -> items.add("""{"videoWithContextRenderer":null}""")
                    3 -> items.add("""{"videoWithContextRenderer":{"headline":null,"shortBylineText":{"runs":[]}}}""")
                    4 -> items.add("""{"videoWithContextRenderer":{"headline":{"runs":[{"text":null}]}}}""")
                    5 -> items.add(card(Normalizer.normalize(t, Normalizer.Form.NFD), c))
                    else -> items.add(card(t, c))
                }
            }
            val out = filter(listOf(kw), items)
            JSONObject(out)                                                     /* still valid JSON */
            for (s in survivors(out)) assertFalse("leak: $s", orc(s).contains(orc(kw)))
        }
    }
}
