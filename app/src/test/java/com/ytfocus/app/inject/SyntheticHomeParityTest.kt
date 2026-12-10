package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * SYNTHETIC Home / Subscriptions pages (no signed-in capture exists): the JSON layer must keep exactly the ids the shared case table
 * (tests/fixtures/synthetic-home/synthetic-cases.json) lists; the DOM layer is checked against the same table by tests/dom-regression/synthetic-home-test.mjs.
 * Runs on rig-a through kotlinc (no gradle): green 2/2 at 442ff033.
 */
class SyntheticHomeParityTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File("../tests/fixtures/synthetic-home")

    private fun ids(o: Any?, out: MutableList<String>) {
        when (o) {
            is JSONObject -> for (k in o.keys()) {
                val v = o.get(k)
                if (k == "videoWithContextRenderer" && v is JSONObject) out.add(v.getString("videoId"))
                else if (k == "compactPlaylistRenderer" && v is JSONObject) out.add(v.getString("playlistId"))
                else if (k == "shortsLockupViewModel" && v is JSONObject) out.add(v.getString("entityId").removePrefix("shorts-shelf-item-"))
                else ids(v, out)
            }
            is JSONArray -> for (i in 0 until o.length()) ids(o.get(i), out)
        }
    }

    private fun cfgOf(c: JSONObject): Config {
        fun list(k: String) = c.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        return Config(hideShorts = c.optBoolean("hideShorts", false), hidePlaylist = c.optBoolean("hidePlaylist", false), keywords = list("keywords"), hideChannels = list("hideChannels"))
    }

    private fun check(file: String) {
        assertTrue("fixture missing: ${dir.absolutePath}/$file", File(dir, file).exists())
        val cases = JSONArray(File(dir, "synthetic-cases.json").readText())
        assertTrue("no cases", cases.length() > 0)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            FilterConfig.update(cfgOf(c.getJSONObject("cfg")))
            val out = JSONObject(JsonFilter.process(File(dir, file).readText(), false))
            val got = mutableListOf<String>(); ids(out, got)
            val want = c.getJSONArray("kept").let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals("$file: ${c.getString("name")}", want, got)
        }
    }

    @Test fun homeSyntheticMatchesCaseTable() = check("home-synthetic.json")
    @Test fun subscriptionsSyntheticMatchesCaseTable() = check("subscriptions-synthetic.json")
}
