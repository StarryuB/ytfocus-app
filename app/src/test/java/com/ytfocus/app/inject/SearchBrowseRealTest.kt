package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Real /youtubei/v1/search (+continuations) in /work/ytf/real and browse (channel home, channel Videos tab, +continuations)
 *  in /work/ytf/real2. Skips when absent. Home/Subscriptions are not covered (anonymous gives no items). */
class SearchBrowseRealTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val d1 = File(System.getenv("YTF_REAL_DIR") ?: "/work/ytf/real")
    private val d2 = File(System.getenv("YTF_REAL2_DIR") ?: "/work/ytf/real2")
    private fun search() = (d1.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).sortedBy { it.name }
    private fun browse() = (d2.listFiles { f -> (f.name.startsWith("ch_") || f.name.startsWith("chv_")) && f.name.endsWith(".json") } ?: emptyArray()).sortedBy { it.name }

    private class It(val title: String, val kind: String)
    private fun text(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        o.optString("content").takeIf { it.isNotEmpty() }?.let { return it }
        val r = o.optJSONArray("runs") ?: return ""
        return (0 until r.length()).joinToString("") { r.optJSONObject(it)?.optString("text") ?: "" }
    }
    private fun items(n: Any?, out: MutableList<It>) {
        when (n) {
            is JSONObject -> {
                n.optJSONObject("videoRenderer")?.let { out.add(It(text(it.optJSONObject("title")), "video")) }
                n.optJSONObject("channelVideoPlayerRenderer")?.let { out.add(It(text(it.optJSONObject("title")), "video")) }
                n.optJSONObject("lockupViewModel")?.let { l ->
                    if (l.optString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO")
                        out.add(It(text(l.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")), "video"))
                }
                for (k in n.keys()) items(n.opt(k), out)
            }
            is JSONArray -> for (i in 0 until n.length()) items(n.opt(i), out)
        }
    }
    private fun norm(s: String) = JsonFilter.norm(s)

    private fun accuracy(label: String, files: List<File>) {
        var total = 0; var should = 0; var left = 0; var wrongGone = 0
        var sShould = 0; var sKept = 0; var sWrong = 0; var used = 0
        for (f in files) {
            val txt = f.readText()
            val before = ArrayList<It>(); items(JSONObject(txt), before)
            /* Skip a word that is a word of the page's own channel name: on a channel answer the page channel stands in for every card,
               so a keyword matching it hides the whole page (documented rule, measured on ch_SonTungMTP: "=tung" removed all 47). */
            val page = JsonFilter.channelPageName(JSONObject(txt))
            val word = before.asSequence().mapNotNull { l -> norm(l.title).split(Regex("[^a-z]+")).firstOrNull { it.length >= 4 } }
                .firstOrNull { w -> page.isEmpty() || !JsonFilter.wordHit(w, page) } ?: continue
            used++
            val hit = Regex("(?<![a-z])$word(?![a-z])")
            FilterConfig.update(Config(keywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false))
            val a = ArrayList<It>(); items(JSONObject(JsonFilter.process(txt)), a)
            val exp = before.count { hit.containsMatchIn(norm(it.title)) }
            val l = a.count { hit.containsMatchIn(norm(it.title)) }
            total += before.size; should += exp; left += l; wrongGone += (before.size - exp) - (a.size - l)
            FilterConfig.update(Config(showKeywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false, showOnChannels = true))
            val s = ArrayList<It>(); items(JSONObject(JsonFilter.process(txt)), s)
            sShould += exp; sKept += s.count { hit.containsMatchIn(norm(it.title)) }; sWrong += s.count { !hit.containsMatchIn(norm(it.title)) }
        }
        println("SBREAL $label files=${files.size} withWord=$used videos=$total hide: shouldGo=$should matchingLeft=$left nonMatchingWronglyGone=$wrongGone | showOnly: shouldKeep=$sShould kept=$sKept nonMatchingLeft=$sWrong")
        assertEquals("$label hide: matching left", 0, left)
        assertEquals("$label hide: non-matching removed", 0, wrongGone)
        assertEquals("$label show-only: matching kept", sShould, sKept)
        assertEquals("$label show-only: non-matching left", 0, sWrong)
    }

    @Test fun searchAccuracy() { com.ytfocus.app.RealData.require(search().isNotEmpty()); accuracy("search", search()) }
    @Test fun browseAccuracy() { com.ytfocus.app.RealData.require(browse().isNotEmpty()); accuracy("browse", browse()) }

    private val handled = setOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoWithContextRenderer", "playlistVideoRenderer",
        "lockupViewModel", "reelItemRenderer", "shortsLockupViewModel", "videoCardRenderer", "movieRenderer",
        "structuredDescriptionVideoLockupRenderer", "mediaLockupRenderer", "channelVideoPlayerRenderer", "channelRenderer", "gridChannelRenderer", "compactChannelRenderer",
        "playlistRenderer", "compactPlaylistRenderer", "gridPlaylistRenderer", "radioRenderer", "compactRadioRenderer")
    private fun videoLike(o: JSONObject, d: Int = 0): Boolean {
        if (o.has("videoId") || o.has("watchEndpoint")) return true
        if (d >= 3) return false
        for (k in o.keys()) { val v = o.opt(k); if (v is JSONObject && videoLike(v, d + 1)) return true }
        return false
    }
    private fun unknown(n: Any?, out: MutableMap<String, Int>) {
        when (n) {
            is JSONObject -> for (k in n.keys()) {
                val v = n.opt(k)
                if (v is JSONObject && (k.endsWith("Renderer") || k.endsWith("ViewModel")) && k !in handled && v.has("title") && videoLike(v)) out.merge(k, 1, Int::plus)
                unknown(v, out)
            }
            is JSONArray -> for (i in 0 until n.length()) unknown(n.opt(i), out)
        }
    }

    @Test fun unknownRenderers() {
        val files = search() + browse()
        com.ytfocus.app.RealData.require(files.isNotEmpty())
        val m = sortedMapOf<String, Int>()
        for (f in files) unknown(JSONObject(f.readText()), m)
        println("SBREAL unknown video-like renderer keys: $m")
        val accepted = setOf("macroMarkersListItemRenderer", "videoPrimaryInfoRenderer", "playerOverlayAutoplayRenderer", "endScreenVideoRenderer", "endScreenPlaylistRenderer",
            /* shelfRenderer: a container, its items are lockups and are filtered. */ "shelfRenderer")
        assertTrue("new video-like renderers without a rule: ${m.keys - accepted}", (m.keys - accepted).isEmpty())
    }
}
