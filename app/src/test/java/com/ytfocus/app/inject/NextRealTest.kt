package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** watch-next (/youtubei/v1/next) first pages and continuations, real captures. Skips when /data/ytfocus/real2 is absent. */
class NextRealTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File(System.getenv("YTF_REAL2_DIR") ?: "/data/ytfocus/real2")
    private fun files() = (dir.listFiles { f -> f.name.startsWith("next_") && f.name.endsWith(".json") } ?: emptyArray()).sortedBy { it.name }

    private class L(val title: String, val type: String)
    private fun lockups(n: Any?, out: MutableList<L>) {
        when (n) {
            is JSONObject -> {
                val l = n.optJSONObject("lockupViewModel")
                if (l != null) out.add(L(l.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")?.optString("content") ?: "", l.optString("contentType")))
                for (k in n.keys()) lockups(n.opt(k), out)
            }
            is JSONArray -> for (i in 0 until n.length()) lockups(n.opt(i), out)
        }
    }

    /** Keys of video-like objects (carry a videoId or a watchEndpoint within 3 levels and a title) that JsonFilter has no rule for. */
    private val handled = setOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoWithContextRenderer", "playlistVideoRenderer",
        "lockupViewModel", "reelItemRenderer", "shortsLockupViewModel", "videoCardRenderer", "movieRenderer",
        "structuredDescriptionVideoLockupRenderer", "mediaLockupRenderer")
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

    @Test fun hideAndShowOnlyOnRealNext() {
        com.ytfocus.app.RealData.require(files().isNotEmpty())
        var total = 0; var shouldGo = 0; var wronglyKept = 0; var wronglyGone = 0
        var showKept = 0; var showShould = 0; var showWrong = 0
        for (f in files()) {
            val txt = f.readText()
            val before = ArrayList<L>(); lockups(JSONObject(txt), before)
            val vids = before.filter { it.type == "LOCKUP_CONTENT_TYPE_VIDEO" }
            val word = vids.firstNotNullOfOrNull { l -> JsonFilter.norm(l.title).split(Regex("[^a-z]+")).firstOrNull { it.length >= 4 } } ?: continue
            val hit = Regex("(?<![a-z])$word(?![a-z])")
            // Hide
            FilterConfig.update(Config(keywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false))
            val after = ArrayList<L>(); lockups(JSONObject(JsonFilter.process(txt)), after)
            val exp = before.count { hit.containsMatchIn(JsonFilter.norm(it.title)) }
            val left = after.count { hit.containsMatchIn(JsonFilter.norm(it.title)) }
            total += before.size; shouldGo += exp; wronglyKept += left; wronglyGone += (before.size - exp) - (after.size - left)
            // Show-only
            FilterConfig.update(Config(showKeywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false, showOnChannels = true))
            val s = ArrayList<L>(); lockups(JSONObject(JsonFilter.process(txt)), s)
            val keepExp = vids.count { hit.containsMatchIn(JsonFilter.norm(it.title)) }
            val keepGot = s.count { it.type == "LOCKUP_CONTENT_TYPE_VIDEO" && hit.containsMatchIn(JsonFilter.norm(it.title)) }
            val nonMatchLeft = s.count { it.type == "LOCKUP_CONTENT_TYPE_VIDEO" && !hit.containsMatchIn(JsonFilter.norm(it.title)) }
            showShould += keepExp; showKept += keepGot; showWrong += nonMatchLeft
        }
        println("NEXTREAL files=${files().size} lockups=$total hide: shouldGo=$shouldGo wronglyKept=$wronglyKept wronglyGone=$wronglyGone | showOnly: shouldKeep=$showShould kept=$showKept nonMatchingLeft=$showWrong")
        assertEquals("hide: matching lockups left", 0, wronglyKept)
        assertEquals("hide: non-matching lockups removed", 0, wronglyGone)
        assertEquals("show-only: matching kept", showShould, showKept)
        assertEquals("show-only: non-matching left", 0, showWrong)
    }

    @Test fun unknownVideoLikeRenderers() {
        com.ytfocus.app.RealData.require(files().isNotEmpty())
        val m = sortedMapOf<String, Int>()
        for (f in files()) unknown(JSONObject(f.readText()), m)
        println("NEXTREAL unknown video-like renderer keys: $m")
        /* Known and deliberately not item-filtered: end screen cards (hideEndscreen), chapters inside a video, the autoplay overlay
           (disableAutoplay) and the primary info of the video being watched. Anything else is a new renderer to look at. */
        val accepted = setOf("endScreenVideoRenderer", "endScreenPlaylistRenderer", "macroMarkersListItemRenderer", "playerOverlayAutoplayRenderer", "videoPrimaryInfoRenderer")
        assertTrue("new video-like renderers without a rule: ${m.keys - accepted}", (m.keys - accepted).isEmpty())
    }
}
