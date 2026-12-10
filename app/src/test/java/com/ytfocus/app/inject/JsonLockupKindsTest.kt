package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane lockup-kinds. NOT COMPILED, NOT RUN (gradle gate). RED / GREEN here is "by reading" only: the oracle (tests/dom-regression/corpus-lockupkinds-gen.mjs, plain JS, ran
 * under node) says what a filter that follows the decision below should keep; against the OLD JsonFilter the cases marked (RED) fail by reading, nothing was run.
 * Decision (parent, 2026-12-08): hidePlaylist/hideMixes act on every playlist-like lockup (PLAYLIST, COURSE, PODCAST); hideChannels, channel keywords and Show-only channels
 * read the channel of PLAYLIST and COURSE lockups too (row 0 part 0 of lockupMetadataViewModel.metadata, checked on the real 3Blue1Brown channel answer: "3Blue1Brown", and
 * "Khan Academy" for a playlist of another channel). PODCAST row 0 part 0 ("Grant Sanderson", "Ben, Ben and Blue") is not proven to be a channel, so it is not read. MOVIE: title only.
 * Cards: the 10 non-video lockupViewModel of tests/fixtures/json-corpus/real-ch-3Blue1Brown.json.gz (6 PLAYLIST+COURSE of 3Blue1Brown/Khan, 2 PODCAST, ...; count in the vector file).
 * Vectors: tests/fixtures/json-lockupkinds-vectors.json.gz. Compared: the surviving non-video lockups as "TYPE|contentId|title"; plus, when videosUntouched, the video lockup count.
 * RED against the OLD JsonFilter, by reading (node oracle numbers, 10 cards): hidePlaylist-all-list-kinds (old removes the 4 PLAYLIST only, expected all 10), hideChannel-3Blue1Brown (expected 7 removed,
 * old 0: channel of a non-video lockup is not read), hideChannel-Khan-Academy (expected 1, old 0), hideKeyword-channel-word-khan (expected 1, old 0), showChannel-Khan-Academy (expected 1 survivor, old 0).
 * Controls, same before and after: control-nothing-set, hideChannel-podcast-host-not-a-channel (PODCAST channel is not read), hideKeyword-title-podcast (title match, already worked).
 */
class JsonLockupKindsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun gz(p: String) = GZIPInputStream(File(p).inputStream()).readBytes().toString(Charsets.UTF_8)
    private val vec = JSONObject(gz("../tests/fixtures/json-lockupkinds-vectors.json.gz"))
    private val text = gz("../tests/fixtures/json-corpus/real-ch-3Blue1Brown.json.gz")
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }

    private fun titleOf(c: JSONObject) = c.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("title")?.optString("content") ?: ""
    private fun keyOf(c: JSONObject) = c.getString("contentType").removePrefix("LOCKUP_CONTENT_TYPE_") + "|" + c.optString("contentId") + "|" + titleOf(c)
    private fun lockups(n: Any?, out: MutableList<JSONObject>) {
        when (n) {
            is JSONArray -> for (i in 0 until n.length()) lockups(n.opt(i), out)
            is JSONObject -> for (k in n.keys()) { val v = n.opt(k); if (k == "lockupViewModel" && v is JSONObject) out.add(v); lockups(v, out) }
        }
    }
    private fun cfgOf(c: JSONObject) = Config(
        keywords = strs(c.getJSONArray("keywords")), hideChannels = strs(c.getJSONArray("hideChannels")),
        showKeywords = strs(c.getJSONArray("showKeywords")), showChannels = strs(c.getJSONArray("showChannels")),
        hideShorts = false, hideMixes = c.getBoolean("hideMixes"), hidePlaylist = c.getBoolean("hidePlaylist"), hideInaptShelves = false)

    @Test fun sourceHasTheKindsTheVectorsWereMadeFrom() {
        val all = ArrayList<JSONObject>(); lockups(JSONObject(text), all)
        val nonVideo = all.filter { it.getString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO" }
        assertEquals("non-video lockups in the capture", vec.getInt("cards"), nonVideo.size)
        assertEquals("video lockups in the capture", vec.getInt("videos"), all.size - nonVideo.size)
        val kinds = vec.getJSONObject("kinds")
        for (k in kinds.keys()) assertEquals("count of $k", kinds.getInt(k), nonVideo.count { it.getString("contentType") == k })
    }

    @Test fun everyCaseKeepsExactlyTheExpectedNonVideoLockups() {
        val cs = vec.getJSONArray("cases")
        val before = ArrayList<JSONObject>(); lockups(JSONObject(text), before)
        val videosBefore = before.count { it.getString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO" }
        for (i in 0 until cs.length()) {
            val c = cs.getJSONObject(i); val name = c.getString("name")
            FilterConfig.update(cfgOf(c.getJSONObject("cfg")))
            val out = JsonFilter.process(text)
            val parsed = try { JSONObject(out) } catch (e: Exception) { fail("$name: output is not valid JSON: ${e.message}"); return }
            val after = ArrayList<JSONObject>(); lockups(parsed, after)
            val nonVideo = after.filter { it.getString("contentType") != "LOCKUP_CONTENT_TYPE_VIDEO" }.map { keyOf(it) }.sorted()
            assertEquals("$name: surviving non-video lockups", strs(c.getJSONArray("survivors")), nonVideo)
            if (c.getBoolean("videosUntouched")) assertEquals("$name: no video lockup may change", videosBefore, after.count { it.getString("contentType") == "LOCKUP_CONTENT_TYPE_VIDEO" })
        }
    }
}
