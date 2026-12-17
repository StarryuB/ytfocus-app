package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/blocker-parity-fuzz. tests/fixtures/blocker-fuzz.json: 3000 fixed-seed cases (tools/gen-blocker-fuzz.py), each with the answer of the REAL injection.js cardBlocked
 * (node tools/blocker-fuzz-test.js --write). Here JsonFilter.Blocker.blocks gets the same config/title/channel through norm(); any difference is RED. NOT run here (no JVM on the rig).
 */
class BlockerFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx = JSONObject(File("../tests/fixtures/blocker-fuzz.json").readText())
    private fun l(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    @Test fun kotlinBlockerEqualsInjectionJsOnFuzz() {
        val a = fx.getJSONArray("cases"); val bad = ArrayList<String>()
        for (i in 0 until a.length()) {
            val v = a.getJSONObject(i)
            val got = try {
                val cfg = Config(keywords = l(v.getJSONArray("hk")), hideChannels = l(v.getJSONArray("hc")), showKeywords = l(v.getJSONArray("sk")), showChannels = l(v.getJSONArray("sc")))
                /* blocks(String, String) builds the folded and the exact form itself; handing it norm(title) left the
                   exact form folded, so since the accent rule of 2026-12-17 an accented keyword or channel could never
                   match (331 of these 3000 cases answer differently that way, measured by replaying the page script on
                   a pre-folded title). The fixture is the page's answer on the raw text, so the raw text goes in. */
                JsonFilter.Blocker(cfg, v.getBoolean("exempt")).blocks(v.getString("title"), v.getString("channel"))
            } catch (e: Throwable) { bad.add("#$i threw $e"); continue }
            if (got != v.getBoolean("blocked")) bad.add("#$i Kotlin=$got JS=${v.getBoolean("blocked")} $v")
        }
        assertTrue("${bad.size} of ${a.length()} differ (first 20):\n" + bad.take(20).joinToString("\n"), bad.isEmpty())
    }
}
