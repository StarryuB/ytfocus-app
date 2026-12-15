package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Regression over real anonymous youtubei browse (channel, channel videos) and next (watch) captures, lockupViewModel era.
 *  Runs only when YTF_REAL2_DIR (default /work/ytf/real2) exists. */
class RealPayload2Test {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File(System.getenv("YTF_REAL2_DIR") ?: "/work/ytf/real2")

    private class L(val title: String, val type: String, val id: String)
    private fun lockups(n: Any?, out: MutableList<L>) {
        when (n) {
            is JSONObject -> {
                val l = n.optJSONObject("lockupViewModel")
                if (l != null) out.add(L(l.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")?.optString("content") ?: "",
                    l.optString("contentType"), l.optString("contentId")))
                for (k in n.keys()) lockups(n.opt(k), out)
            }
            is JSONArray -> for (i in 0 until n.length()) lockups(n.opt(i), out)
        }
    }
    private fun files() = dir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }

    @Test fun keywordHidesRealLockups() {
        com.ytfocus.app.RealData.require(dir.isDirectory)
        var exercised = 0
        for (f in files()) {
            val txt = f.readText()
            val before = ArrayList<L>(); lockups(JSONObject(txt), before)
            /* The keyword must not be a word of the page's own channel name: on a channel answer the page channel stands in for every
               card, so a keyword matching it hides the whole page - the documented rule (JsonFilterChannelPageTest, kw6 decision
               2026-12-14), measured on ch_SonTungMTP (page channel "Sơn Tùng M-TP Official"): "=tung" removed all 47 lockups,
               "=supercar" removed exactly its 2 title matches. Pick a word outside the page channel, else this file proves nothing
               about the title rule. */
            val page = JsonFilter.channelPageName(JSONObject(txt))
            val word = before.filter { it.type == "LOCKUP_CONTENT_TYPE_VIDEO" }.asSequence()
                .mapNotNull { l -> JsonFilter.norm(l.title).split(Regex("[^A-Za-z]+")).firstOrNull { it.length >= 4 }?.lowercase() }
                .firstOrNull { w -> page.isEmpty() || !JsonFilter.wordHit(w, page) } ?: continue
            FilterConfig.update(Config(keywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false))
            val out = JsonFilter.process(txt)
            val after = ArrayList<L>(); lockups(JSONObject(out), after)
            val hit = Regex("(?<![A-Za-z])$word(?![A-Za-z])", RegexOption.IGNORE_CASE)
            val expectGone = before.count { hit.containsMatchIn(JsonFilter.norm(it.title)) }
            val leftWithWord = after.count { hit.containsMatchIn(JsonFilter.norm(it.title)) }
            assertEquals("${f.name}: lockups with '$word' left", 0, leftWithWord)
            assertEquals("${f.name}: only matching lockups removed", before.size - expectGone, after.size)
            if (expectGone > 0) exercised++
        }
        assertTrue("at least some real lockups were matched", exercised > 0)
    }

    @Test fun playlistAndMixLockupsHiddenByToggles() {
        com.ytfocus.app.RealData.require(dir.isDirectory)
        var pl = 0
        for (f in files()) {
            val txt = f.readText()
            val before = ArrayList<L>(); lockups(JSONObject(txt), before)
            val plists = before.count { it.type == "LOCKUP_CONTENT_TYPE_PLAYLIST" }
            if (plists == 0) continue
            pl += plists
            FilterConfig.update(Config(hidePlaylist = true, hideMixes = true, hideShorts = false))
            val after = ArrayList<L>(); lockups(JSONObject(JsonFilter.process(txt)), after)
            assertEquals("${f.name}: playlist/mix lockups left", 0, after.count { it.type == "LOCKUP_CONTENT_TYPE_PLAYLIST" })
        }
        println("REAL2 playlist lockups seen: $pl")
    }

    @Test fun noRulesIsIdentity() {
        com.ytfocus.app.RealData.require(dir.isDirectory)
        FilterConfig.update(Config(hideShorts = false, hidePlaylist = false, hideMixes = false))
        for (f in files()) { val t = f.readText(); assertSame(f.name, t, JsonFilter.process(t)) }
    }

    @Test fun validJsonAfterDefaultFilter() {
        com.ytfocus.app.RealData.require(dir.isDirectory)
        FilterConfig.update(Config(keywords = listOf("the", "video")))
        for (f in files()) JSONObject(JsonFilter.process(f.readText()))
    }
}
