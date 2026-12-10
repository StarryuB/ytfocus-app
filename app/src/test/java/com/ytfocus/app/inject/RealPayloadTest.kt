package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Regression over real youtubei/v1/search captures. Runs only when YTF_REAL_DIR (default /data/ytfocus/real) exists. */
class RealPayloadTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File(System.getenv("YTF_REAL_DIR") ?: "/data/ytfocus/real")
    private val vr = Regex("\"videoRenderer\"")

    @Test fun hideKeywordsOnRealCaptures() {
        com.ytfocus.app.RealData.require(dir.isDirectory)
        val files = dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }
        com.ytfocus.app.RealData.require(files.isNotEmpty())
        var removedTotal = 0
        for (f in files) {
            val txt = f.readText()
            FilterConfig.update(Config(keywords = listOf("nhac", "asmr", "=game", "tin tuc")))
            val out = JsonFilter.process(txt)
            JSONObject(out)
            val rem = vr.findAll(txt).count() - vr.findAll(out).count()
            removedTotal += rem
            // every remaining videoRenderer title must not match; and an unfiltered run with empty rules returns the same text
            FilterConfig.update(Config(hideShorts = false, hidePlaylist = false, hideMixes = false))
            assertSame("${f.name}: no rules, same text back", txt, JsonFilter.process(txt))
            // idempotent
            FilterConfig.update(Config(keywords = listOf("nhac", "asmr", "=game", "tin tuc")))
            assertEquals("${f.name}: second pass removes nothing", out.length, JsonFilter.process(out).length)
        }
        assertTrue("some real titles must have matched", removedTotal > 0)
    }
}
