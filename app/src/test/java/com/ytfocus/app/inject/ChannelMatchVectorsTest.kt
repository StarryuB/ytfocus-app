package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/channel-match-vectors. tests/fixtures/channel-match-vectors.json: hand-written spec for hideChannels (whole-word channel names, TED vs TED-Ed, Vevo, @handle, accents, emoji,
 * full-width, AT&T, Q&A, symbol-only, regex characters). Read by node tools/channel-match-vectors-test.js (injection.js chanKw, 60 pass on the rig) and here (JsonFilter, one card
 * whose channel is the vector). Hide side only: a channel list that matches hides the card. NOT run here (no JVM on the rig).
 */
class ChannelMatchVectorsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* ProcessStateRulePinTest; it applies the deadline rule too */
    private val fx = JSONObject(File("../tests/fixtures/channel-match-vectors.json").readText())
    @After fun reset() { FilterConfig.update(Config()) }

    @Test fun channelListsMatchTheSharedVectors() {
        val a = fx.getJSONArray("match"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i)
            val chs = v.getJSONArray("chs").let { k -> (0 until k.length()).map { k.getString(it) } }
            val channel = v.getString("channel")
            val hit = try {
                FilterConfig.update(Config(hideChannels = chs))
                val card = JSONObject().put("videoWithContextRenderer", JSONObject().put("videoId", "v")
                    .put("headline", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "Plain title"))))
                    .put("shortBylineText", JSONObject().put("runs", JSONArray().put(JSONObject().put("text", channel)))))
                JSONObject(JsonFilter.process(JSONObject().put("contents", JSONArray().put(card)).toString(), false)).getJSONArray("contents").length() == 0
            } catch (e: Throwable) { bad.add("threw $e for $chs"); continue }
            if (hit != v.getBoolean("match")) bad.add("chs=$chs channel='$channel': Kotlin ${if (hit) "hides" else "keeps"}, want ${if (v.getBoolean("match")) "hide" else "keep"}")
        }
        assertTrue("${bad.size} differences:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
