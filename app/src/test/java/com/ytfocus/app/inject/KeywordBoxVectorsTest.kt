package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/home-keyword-ime-final. tests/fixtures/keyword-box-vectors.json (tools/gen-keyword-box-vectors.py): the keyword box limits written as a spec in code points:
 * 2000 lines, 200 code points per line cut at a cluster boundary (emoji, ZWJ sequence, letter + mark), pad-only lines dropped, pasted 1M-character text, dedupe of
 * NFC/NFD, full-width, sharp s, curly quotes, spaces (accents and emoji variants stay distinct). JS side: node tools/keyword-box-vectors-test.js (a merged pair is one keyword
 * to the filter). NOT run here (no JVM on the rig).
 */
class KeywordBoxVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx = JSONObject(File("../tests/fixtures/keyword-box-vectors.json").readText())
    private fun cps(s: String) = s.codePointCount(0, s.length)

    /* 2026-12-19: text entering the box is composed to NFC before it is measured or stored, so a paste that arrives
       decomposed is measured, cut and stored as the composed spelling. One assertion per set, so a later change cannot
       quietly go back to keeping NFD. */
    @Test fun decomposedTextIsStoredComposed() {
        assertEquals(listOf("Vi\u1ec7t"), KeywordText.lines("Vie\u0323\u0302t"))
        assertEquals("Vi\u1ec7t", KeywordText.clamp("Vie\u0323\u0302t"))
    }

    @Test fun linesAndOverLimitMatchTheSpec() {
        val a = fx.getJSONArray("lines"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i); val raw = v.getString("raw")
            val want = v.getJSONArray("lines").let { l -> (0 until l.length()).map { l.getString(it) } }
            val got = KeywordText.lines(raw)
            if (got != want) bad.add("#$i lines: got ${got.size} lines (first lens ${got.take(3).map { cps(it) }}), want ${want.size} (first lens ${want.take(3).map { cps(it) }}) raw=${raw.take(40).map { "%04x".format(it.code) }}")
            if (!v.isNull("over") && KeywordText.overLimit(raw) != v.getBoolean("over")) bad.add("#$i overLimit: got ${KeywordText.overLimit(raw)}, want ${v.getBoolean("over")}")
            if (KeywordText.clamp(raw) != want.joinToString("\n")) bad.add("#$i clamp differs from lines")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun pastedHugeTextIsCutAndFast() {
        val a = fx.getJSONArray("big"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val g = a.getJSONObject(i); val unit = g.getString("rep") + g.getString("sep")
            val raw = StringBuilder().also { sb -> repeat(g.getInt("n")) { sb.append(unit) } }.toString()
            val t0 = System.nanoTime(); val got = KeywordText.lines(raw); val over = KeywordText.overLimit(raw); val ms = (System.nanoTime() - t0) / 1_000_000
            if (got.size != g.getInt("count")) bad.add("#$i count ${got.size}, want ${g.getInt("count")}")
            else if (got.isNotEmpty() && cps(got[0]) != g.getInt("first_len")) bad.add("#$i first line has ${cps(got[0])} code points, want ${g.getInt("first_len")}")
            if (over != g.getBoolean("over")) bad.add("#$i overLimit $over, want ${g.getBoolean("over")}")
            if (ms > com.ytfocus.app.Slow.ms(5_000)) bad.add("#$i took $ms ms")
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun dedupeMergesExactlyTheSpecPairs() {
        val a = fx.getJSONArray("dedupe"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i); val x = v.getString("a"); val y = v.getString("b")
            val kept = KeywordText.dedupe(listOf(x, y)); val dup = kept.size == 1
            if (dup != v.getBoolean("dup")) bad.add("#$i ${listOf(x, y).map { s -> s.map { "%04x".format(it.code) } }}: kept ${kept.size}, want ${if (v.getBoolean("dup")) 1 else 2}")
            if (dup && kept[0] != x) bad.add("#$i first spelling must stay")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
