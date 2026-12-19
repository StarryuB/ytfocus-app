package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/ime-vi-vectors. tests/fixtures/ime-vi-vectors.json is hand-written spec for Vietnamese keyword input. "match" is read by node tools/ime-vi-vectors-test.js
 * (injection.js, passes on the rig) and here (JsonFilter on a one-card page); "lines" and "dedupe" are Kotlin only (KeywordText). NOT run here (no JVM on the rig).
 */
class ImeViVectorsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val fx = JSONObject(File("../tests/fixtures/ime-vi-vectors.json").readText())
    @After fun reset() { FilterConfig.update(Config()) }
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    /* 2026-12-19: a Vietnamese paste that arrives decomposed leaves the box composed (KeywordText composes NFC at its
       entry points), so the stored keyword is the composed spelling. */
    @Test fun pastedDecomposedTextIsStoredComposed() {
        assertEquals(listOf("Vi\u1ec7t"), KeywordText.lines("Vie\u0323\u0302t"))
    }

    @Test fun keywordMatchesTheSharedVectors() {
        val a = fx.getJSONArray("match"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i)
            FilterConfig.update(Config(keywords = listOf(v.getString("kw"))))
            val card = JSONObject().put("videoWithContextRenderer", JSONObject().put("videoId", "v")
                .put("headline", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", v.getString("title")))))
                .put("shortBylineText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Kenh")))))
            val out = JSONObject(JsonFilter.process(JSONObject().put("contents", JSONArray().put(card)).toString(), false))
            val hit = out.getJSONArray("contents").length() == 0
            if (hit != v.getBoolean("hit")) bad.add("kw='${v.getString("kw")}' title='${v.getString("title")}': Kotlin ${if (hit) "hides" else "keeps"}, want ${if (v.getBoolean("hit")) "hide" else "keep"}")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun pastedTextBecomesTheSharedLines() {
        val a = fx.getJSONArray("lines"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) { val v = a.getJSONObject(i); val got = KeywordText.lines(v.getString("raw")); val want = strs(v.getJSONArray("lines")); if (got != want) bad.add("'${v.getString("raw")}' -> $got, want $want") }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    @Test fun dedupeKeepsTheSharedCounts() {
        val a = fx.getJSONArray("dedupe")
        for (i in 0 until a.length()) { val v = a.getJSONObject(i); assertEquals(strs(v.getJSONArray("lines")).toString(), v.getInt("kept"), KeywordText.dedupe(strs(v.getJSONArray("lines"))).size) }
    }
}
