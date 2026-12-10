package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/** Real captures /data/ytfocus/real3 (rig-a, anonymous, hl=vi): search with type filters (channels, playlists, videos) and
 *  continuations, a playlist page, a watch-next with a Mix, and the guide. Skips when the directory is absent. */
class RealCoverageTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val dir = File(System.getenv("YTF_REAL3_DIR") ?: "/data/ytfocus/real3")
    private fun f(n: String) = File(dir, n).takeIf { it.isFile }
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun text(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        o.optString("content").takeIf { it.isNotEmpty() }?.let { return it }
        val r = o.optJSONArray("runs") ?: return ""
        return (0 until r.length()).joinToString("") { r.optJSONObject(it)?.optString("text") ?: "" }
    }
    private fun collect(key: String, n: Any?, out: MutableList<JSONObject>) {
        when (n) {
            is JSONObject -> { n.optJSONObject(key)?.let { out.add(it) }; for (k in n.keys()) collect(key, n.opt(k), out) }
            is JSONArray -> for (i in 0 until n.length()) collect(key, n.opt(i), out)
        }
    }
    private fun wordOf(titles: List<String>): String? =
        titles.firstNotNullOfOrNull { t -> JsonFilter.norm(t).split(Regex("[^a-z]+")).firstOrNull { it.length >= 4 } }

    /** Hide and Show-only on one key of real cards: exact removal, no collateral. */
    private fun accuracy(file: String, key: String, exempt: Boolean = false, titleOf: (JSONObject) -> String) {
        val file1 = f(file); com.ytfocus.app.RealData.require(file1 != null)
        val txt = file1!!.readText()
        val before = ArrayList<JSONObject>(); collect(key, JSONObject(txt), before)
        assertTrue("$file has $key", before.isNotEmpty())
        val word = wordOf(before.map(titleOf)); com.ytfocus.app.RealData.require(word != null)
        val hit = Regex("(?<![a-z])$word(?![a-z])")
        val exp = before.count { hit.containsMatchIn(JsonFilter.norm(titleOf(it))) }
        FilterConfig.update(Config(keywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false))
        val a = ArrayList<JSONObject>(); collect(key, JSONObject(JsonFilter.process(txt, exempt)), a)
        assertEquals("$file hide: only the matching $key go", before.size - exp, a.size)
        assertEquals("$file hide: none left with '$word'", 0, a.count { hit.containsMatchIn(JsonFilter.norm(titleOf(it))) })
        if (!exempt) {
            FilterConfig.update(Config(showKeywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false, showOnChannels = true))
            val s = ArrayList<JSONObject>(); collect(key, JSONObject(JsonFilter.process(txt)), s)
            assertEquals("$file show-only keeps exactly the matching $key", exp, s.size)
        } else {
            // exempt page (library): Show-only must not thin it out, only Hide may
            FilterConfig.update(Config(showKeywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false, showOnChannels = true))
            val s = ArrayList<JSONObject>(); collect(key, JSONObject(JsonFilter.process(txt, exempt)), s)
            assertEquals("$file exempt: Show-only must leave every $key in place", before.size, s.size)
        }
        println("RC3 $file $key total=${before.size} matched=$exp word=$word")
    }

    @Test fun searchChannelsFirstPage() = accuracy("search_channel.json", "channelRenderer") { text(it.optJSONObject("title")) }
    @Test fun searchChannelsContinuation() = accuracy("search_channel_c1.json", "channelRenderer") { text(it.optJSONObject("title")) }
    @Test fun searchVideosTypeFilterFirstPage() = accuracy("search_shorts.json", "videoRenderer") { text(it.optJSONObject("title")) }
    @Test fun searchVideosTypeFilterContinuation() = accuracy("search_shorts_c1.json", "videoRenderer") { text(it.optJSONObject("title")) }

    @Test fun playlistPageHideAppliesShowOnlyDoesNot() {
        // /playlist (VL...) is the user's library area: Show-only is not applied (exemptShow), Hide keywords still are.
        accuracy("playlist.json", "lockupViewModel", exempt = true) { text(it.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")) }
    }

    @Test fun searchPlaylistLockupsFollowHidePlaylist() {
        val file = f("search_playlist.json"); com.ytfocus.app.RealData.require(file != null)
        val txt = file!!.readText()
        val all = ArrayList<JSONObject>(); collect("lockupViewModel", JSONObject(txt), all)
        val lists = all.count { it.optString("contentType") == "LOCKUP_CONTENT_TYPE_PLAYLIST" }
        assertTrue("capture has playlist lockups", lists > 0)
        FilterConfig.update(Config(hidePlaylist = true, hideMixes = false, hideShorts = false))
        val on = ArrayList<JSONObject>(); collect("lockupViewModel", JSONObject(JsonFilter.process(txt)), on)
        assertTrue("no non-Mix playlist lockup left when hidePlaylist is on",
            on.none { it.optString("contentType") == "LOCKUP_CONTENT_TYPE_PLAYLIST" && !it.optString("contentId").startsWith("RD") })
        FilterConfig.update(Config(hidePlaylist = false, hideMixes = false, hideShorts = false))
        assertSame("hidePlaylist off and no rules: same text back", txt, JsonFilter.process(txt))
        println("RC3 search_playlist lockups=${all.size} playlist=$lists leftWithHidePlaylist=${on.size}")
    }

    /* playlistPanelVideoRenderer is in VIDEO_KEYS (95d0c17f), and Hide always wins: a Hide keyword removes matching items of the watch queue. */
    @Test fun watchNextMixPanelHideKeywordRemovesItsItems() {
        val file = f("next_mix.json"); com.ytfocus.app.RealData.require(file != null)
        val txt = file!!.readText()
        val panel = ArrayList<JSONObject>(); collect("playlistPanelVideoRenderer", JSONObject(txt), panel)
        assertTrue(panel.size > 0)
        val word = wordOf(panel.map { text(it.optJSONObject("title")) }); com.ytfocus.app.RealData.require(word != null)
        FilterConfig.update(Config(keywords = listOf("=$word"), hideShorts = false, hidePlaylist = false, hideMixes = false))
        val after = ArrayList<JSONObject>(); collect("playlistPanelVideoRenderer", JSONObject(JsonFilter.process(txt)), after)
        assertTrue("some panel item carries the word, so it goes", after.size < panel.size)
        assertTrue("every item that stays is free of the word", after.none { JsonFilter.Kw("=$word").matches(JsonFilter.norm(text(it.optJSONObject("title")))) })
    }

    /* Show-only is what the own-list watch page does not apply (exemptShow): the queue stays whole. */
    @Test fun watchNextMixPanelIsKeptWhenShowOnlyIsExempt() {
        val file = f("next_mix.json"); com.ytfocus.app.RealData.require(file != null)
        val txt = file!!.readText()
        val panel = ArrayList<JSONObject>(); collect("playlistPanelVideoRenderer", JSONObject(txt), panel)
        assertTrue(panel.size > 0)
        FilterConfig.update(Config(showKeywords = listOf("zzzneverinatitle"), hideShorts = false, hidePlaylist = false, hideMixes = false))
        val after = ArrayList<JSONObject>(); collect("playlistPanelVideoRenderer", JSONObject(JsonFilter.process(txt, true)), after)
        assertEquals(panel.size, after.size)
    }

    @Test fun nextMixRelatedLockupsStillFiltered() = accuracy("next_mix.json", "lockupViewModel") { text(it.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")) }

    @Test fun guideIsUntouched() {
        val file = f("guide.json"); com.ytfocus.app.RealData.require(file != null)
        val txt = file!!.readText()
        FilterConfig.update(Config(keywords = listOf("a", "e", "i", "o", "u"), showKeywords = listOf("zzqx")))
        assertSame("guide has no video items: same text back", txt, JsonFilter.process(txt))
    }
}
