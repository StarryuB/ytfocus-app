package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * lane/fuzz-ytf, critic #24/#25. One fixture (tests/fixtures/layer-parity.json) runs through the JSON layer here and through the
 * DOM layer (injection.js, jsdom) in tests/dom-regression/kw-layer-parity-test.mjs: both must keep the same cards.
 * JSON layer is tried with the channel key before and after the title key. SYNTHETIC cards. Written, NOT yet run (gradle paused).
 */
class LayerParityTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val cases = JSONArray(File("../tests/fixtures/layer-parity.json").readText())
    private fun cfg(o: JSONObject): Config {
        fun l(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        return Config(keywords = l("keywords"), hideChannels = l("hideChannels"), showKeywords = l("showKeywords"), showChannels = l("showChannels"))
    }
    private fun card(title: String, ch: String, channelFirst: Boolean): String {
        val t = """"headline":{"runs":[{"text":"$title"}]}"""
        val c = """"shortBylineText":{"runs":[{"text":"$ch"}]}"""
        return """{"videoWithContextRenderer":{${if (channelFirst) "$c,$t" else "$t,$c"}}}"""
    }
    @Test fun jsonLayerMatchesFixtureInBothKeyOrders() {
        val bad = ArrayList<String>()
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            for (cf in listOf(false, true)) {
                FilterConfig.update(cfg(c.getJSONObject("cfg")))
                val out = JsonFilter.process("""{"contents":[${card(c.getString("title"), c.getString("channel"), cf)},{"x":1}]}""")
                val kept = out.contains(c.getString("title"))
                if (kept != c.getBoolean("kept")) bad.add("${c.getString("name")} channelFirst=$cf kept=$kept")
            }
        }
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }
}
