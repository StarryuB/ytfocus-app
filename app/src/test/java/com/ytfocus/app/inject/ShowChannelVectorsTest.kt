package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/show-channel-vectors. tests/fixtures/show-channel-vectors.json: hide keywords, hide channels, Show-only keywords and channels together, empty show lists, exempt pages.
 * Rule (read from code, same in injection.js cardBlocked and JsonFilter.Blocker.blocks): hide wins; then Show-only keeps a card only if a show keyword matches title or channel,
 * or a show channel matches the channel; empty/blank show lists do not filter; exempt = Show-only ignored. Read by node tools/show-channel-vectors-test.js (50 pass on the rig)
 * and here (one card, JsonFilter.process with exemptShow). NOT run here (no JVM on the rig).
 */
class ShowChannelVectorsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* ProcessStateRulePinTest; it applies the deadline rule too */
    private val fx = JSONObject(File("../tests/fixtures/show-channel-vectors.json").readText())
    @After fun reset() { FilterConfig.update(Config()) }
    private fun l(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    @Test fun showAndHideListsMatchTheSharedVectors() {
        val a = fx.getJSONArray("cases"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i)
            val blocked = try {
                FilterConfig.update(Config(keywords = l(v.getJSONArray("hk")), hideChannels = l(v.getJSONArray("hc")),
                    showKeywords = l(v.getJSONArray("sk")), showChannels = l(v.getJSONArray("sc"))))
                val card = JSONObject().put("videoWithContextRenderer", JSONObject().put("videoId", "v")
                    .put("headline", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", v.getString("title")))))
                    .put("shortBylineText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", v.getString("channel"))))))
                JSONObject(JsonFilter.process(JSONObject().put("contents", JSONArray().put(card)).toString(), v.getBoolean("exempt"))).getJSONArray("contents").length() == 0
            } catch (e: Throwable) { bad.add("threw $e for $v"); continue }
            if (blocked != v.getBoolean("blocked")) bad.add("$v: Kotlin ${if (blocked) "hides" else "keeps"}")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
