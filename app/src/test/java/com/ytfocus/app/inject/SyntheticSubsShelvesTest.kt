package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * SYNTHETIC Subscriptions shelves (Shorts, Posts, Latest posts, Live now, Continue watching, Members only, playlist): JSON layer must keep the ids of
 * tests/fixtures/synthetic-home/subs-shelves-cases.json; the DOM layer is held to the same table by synthetic-subs-shelves-test.mjs. NOT RUN (no gradle in this lane).
 */
class SyntheticSubsShelvesTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File("../tests/fixtures/synthetic-home")

    private fun ids(o: Any?, out: MutableList<String>) {
        when (o) {
            is JSONObject -> for (k in o.keys()) {
                val v = o.get(k)
                when {
                    k == "videoWithContextRenderer" && v is JSONObject -> out.add(v.getString("videoId"))
                    k == "backstagePostRenderer" && v is JSONObject -> out.add(v.getString("postId"))
                    k == "compactPlaylistRenderer" && v is JSONObject -> out.add(v.getString("playlistId"))
                    k == "shortsLockupViewModel" && v is JSONObject -> out.add(v.getString("entityId").removePrefix("shorts-shelf-item-"))
                    else -> ids(v, out)
                }
            }
            is JSONArray -> for (i in 0 until o.length()) ids(o.get(i), out)
        }
    }

    private fun cfgOf(c: JSONObject): Config {
        fun list(k: String) = c.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        return Config(hideShorts = c.optBoolean("hideShorts", false), hidePlaylist = c.optBoolean("hidePlaylist", false), keywords = list("keywords"))
    }

    @Test fun subscriptionsShelvesMatchCaseTable() {
        assertTrue("fixture missing", File(dir, "subscriptions-shelves-synthetic.json").exists())
        val cases = JSONArray(File(dir, "subs-shelves-cases.json").readText())
        assertTrue("no cases", cases.length() > 0)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            FilterConfig.update(cfgOf(c.getJSONObject("cfg")))
            val out = JSONObject(JsonFilter.process(File(dir, "subscriptions-shelves-synthetic.json").readText(), false))
            val got = mutableListOf<String>(); ids(out, got)
            val want = c.getJSONArray("kept").let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals(c.getString("name"), want, got)
        }
    }
}
