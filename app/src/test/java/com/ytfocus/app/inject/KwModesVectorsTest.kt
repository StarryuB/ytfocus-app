package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/kw-modes-vectors. tests/fixtures/kw-modes-vectors.json: hand-written spec for keyword modes (=word, ^prefix, !exclude, lists, one character, punctuation only,
 * 500 characters, double spaces, regex characters typed into a keyword). Read by node tools/kw-modes-vectors-test.js (injection.js, 71 pass on the rig) and here (JsonFilter on
 * a one-card page). A keyword is plain text: it never throws and never acts as a pattern. NOT run here (no JVM on the rig).
 */
class KwModesVectorsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val fx = JSONObject(File("../tests/fixtures/kw-modes-vectors.json").readText())
    @After fun reset() { FilterConfig.update(Config()) }

    @Test fun keywordModesMatchTheSharedVectors() {
        val a = fx.getJSONArray("match"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i)
            val kws = v.getJSONArray("kws").let { k -> (0 until k.length()).map { k.getString(it) } }
            val title = v.getString("title")
            val hit = try {
                FilterConfig.update(Config(keywords = kws))
                val card = JSONObject().put("videoWithContextRenderer", JSONObject().put("videoId", "v")
                    .put("headline", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", title))))
                    .put("shortBylineText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Kenh")))))
                JSONObject(JsonFilter.process(JSONObject().put("contents", JSONArray().put(card)).toString(), false)).getJSONArray("contents").length() == 0
            } catch (e: Throwable) { bad.add("threw $e for $kws"); continue }
            if (hit != v.getBoolean("hit")) bad.add("kws=${kws.map { if (it.length > 20) it.take(6) + "...(${it.length})" else it }} title='${if (title.length > 30) title.take(8) + "...(${title.length})" else title}': Kotlin ${if (hit) "hides" else "keeps"}, want ${if (v.getBoolean("hit")) "hide" else "keep"}")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
