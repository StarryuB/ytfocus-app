package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * SYNTHETIC signed-in Home / Subscriptions (shapes from real captures, see docs/SYNTHETIC-SIGNEDIN.md): the JSON layer must keep the ids and the shelf titles
 * of tests/fixtures/synthetic-home/home-oracle-cases.json and leave the continuationItemRenderer. The DOM layer is held to the same table by
 * tests/dom-regression/synthetic-home-oracle-test.mjs. NOT RUN (no gradle in this lane).
 */
class SyntheticHomeOracleTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File("../tests/fixtures/synthetic-home")

    private fun walk(o: Any?, ids: MutableList<String>, titles: MutableList<String>, cont: IntArray) {
        when (o) {
            is JSONObject -> for (k in o.keys()) {
                val v = o.get(k)
                when {
                    k == "videoWithContextRenderer" && v is JSONObject -> ids.add(v.getString("videoId"))
                    k == "lockupViewModel" && v is JSONObject -> ids.add(v.getString("contentId"))
                    k == "shortsLockupViewModel" && v is JSONObject -> ids.add(v.getString("entityId").removePrefix("shorts-shelf-item-"))
                    k == "richShelfRenderer" && v is JSONObject -> { titles.add(v.getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text")); walk(v, ids, titles, cont) }
                    k == "continuationItemRenderer" -> cont[0]++
                    else -> walk(v, ids, titles, cont)
                }
            }
            is JSONArray -> for (i in 0 until o.length()) walk(o.get(i), ids, titles, cont)
        }
    }

    private fun cfgOf(c: JSONObject): Config {
        fun list(k: String) = c.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        return Config(hideShorts = c.optBoolean("hideShorts", false), keywords = list("keywords"), hideChannels = list("hideChannels"))
    }

    private fun check(file: String) {
        assertTrue("fixture missing: $file", File(dir, file).exists())
        val cases = JSONArray(File(dir, "home-oracle-cases.json").readText())
        assertTrue("no cases", cases.length() > 0)
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            FilterConfig.update(cfgOf(c.getJSONObject("cfg")))
            val out = JSONObject(JsonFilter.process(File(dir, file).readText(), false))
            val ids = mutableListOf<String>(); val titles = mutableListOf<String>(); val cont = IntArray(1)
            walk(out, ids, titles, cont)
            fun strs(k: String) = c.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals("$file ${c.getString("name")} ids", strs("kept"), ids)
            assertEquals("$file ${c.getString("name")} shelves", strs("shelves"), titles)
            assertEquals("$file ${c.getString("name")} continuation", 1, cont[0])
        }
    }

    @Test fun homeOracle() = check("home-oracle-synthetic.json")
    @Test fun subscriptionsOracle() = check("subscriptions-oracle-synthetic.json")
}
