package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/topics-js-parity. tests/fixtures/topic-vectors.json is read by BOTH sides: node tools/topic-vectors-test.js (injection.js in jsdom, run on the rig: 22 norm + 18
 * scenarios pass) and this test (JsonFilter.norm, then Topics.compile + JsonFilter over the same cards). The file holds hand-written spec outcomes, not output of either side.
 * NOT run here (no JVM on the rig).
 */
class TopicVectorsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val fx = JSONObject(File("../tests/fixtures/topic-vectors.json").readText())
    @After fun reset() { FilterConfig.update(Config()) }
    private fun strs(o: JSONObject, k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } }

    @Test fun normMatchesTheSharedVectors() {
        val a = fx.getJSONArray("norm"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) { val v = a.getJSONObject(i); val got = JsonFilter.norm(v.getString("in")); if (got != v.getString("out")) bad.add("${v.getString("in")} -> '$got', want '${v.getString("out")}'") }
        assertTrue("${bad.size} norm differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun compiledTopicsHideTheSameCardsAsTheSharedVectors() {
        val cards = fx.getJSONArray("cards"); val scs = fx.getJSONArray("scenarios"); val bad = ArrayList<String>()
        for (s in 0 until scs.length()) {
            val sc = scs.getJSONObject(s)
            val topics = sc.getJSONArray("topics").let { t -> Topics.fromJson(t.toString()) }
            assertEquals("topics of '${sc.getString("name")}' parse", sc.getJSONArray("topics").length(), topics.size)
            FilterConfig.update(Topics.compile(Config(), topics))
            val arr = JSONArray()
            for (i in 0 until cards.length()) {
                val c = cards.getJSONObject(i)
                arr.put(JSONObject().put("videoWithContextRenderer", JSONObject().put("videoId", "v$i")
                    .put("headline", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", c.getString("title")))))
                    .put("shortBylineText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", c.getString("channel")))))))
            }
            val out = JSONObject(JsonFilter.process(JSONObject().put("contents", arr).toString(), sc.getBoolean("exempt")))
            val kept = HashSet<Int>(); val oa = out.getJSONArray("contents")
            for (i in 0 until oa.length()) kept.add(oa.getJSONObject(i).getJSONObject("videoWithContextRenderer").getString("videoId").substring(1).toInt())
            val want = HashSet<Int>(); sc.getJSONArray("hidden").let { h -> for (i in 0 until h.length()) want.add(h.getInt(i)) }
            for (i in 0 until cards.length()) if ((i !in kept) != (i in want))
                bad.add("${sc.getString("name")}: expected ${if (i in want) "hidden" else "kept"} but Kotlin ${if (i in kept) "keeps" else "hides"} '${cards.getJSONObject(i).getString("title")}'")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
