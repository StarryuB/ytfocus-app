package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-corpus-modes. NOT COMPILED, NOT RUN (gradle gate). RED-first is not possible without a run: these are new invariants, a failure is a finding.
 * Extends JsonCorpusTest to hide "=" (exact word), "^" (prefix), "!" exclusions, hideChannels, Show-only keywords/channels, hide+show, hidePlaylist/hideMixes,
 * over 7 real api captures + 4 real channel captures (tests/fixtures/json-corpus, visitorData scrubbed) + synthetic-kinds (hand-built shapes, not a capture).
 * Vectors: tests/fixtures/json-corpus-modes-vectors.json.gz, made by tests/dom-regression/corpus-modes-gen.mjs (plain JS oracle, no JsonFilter code).
 * Expected = for every array, the ids of the modeled cards it owns that survive, in order.
 */
class JsonModesTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun gz(p: String) = GZIPInputStream(File(p).inputStream()).readBytes().toString(Charsets.UTF_8)
    private val vec = JSONObject(gz("../tests/fixtures/json-corpus-modes-vectors.json.gz"))
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private val model: Set<String> = strs(vec.getJSONArray("model")).toSet()
    private val unkeyed: Set<String> = strs(vec.getJSONArray("unkeyed")).toSet()
    private val idRe = Regex("\"videoId\":\"([^\"]+)\"")
    private val corpus = HashMap<String, String>()
    private fun load(f: String) = corpus.getOrPut(f) { gz("../tests/fixtures/json-corpus/$f.json.gz") }

    private fun idOf(c: JSONObject): String {
        val ids = idRe.findAll(c.toString()).map { it.groupValues[1] }.toSortedSet()
        if (ids.isNotEmpty()) return ids.first()
        for (k in listOf("contentId", "entityId", "channelId", "playlistId")) { val v = c.optString(k); if (v.isNotEmpty()) return v }
        return ""
    }
    /** ids of modeled cards owned by the nearest enclosing array, one entry per array that owns any; sorted (same function as owned() in the generator) */
    private fun owned(doc: Any?, m: Set<String>): List<String> { val res = ArrayList<String>(); inElement(doc, ArrayList(), res, m); return res.sorted() }
    private fun inElement(n: Any?, bag: MutableList<String>, res: MutableList<String>, m: Set<String>) {
        when (n) {
            is JSONArray -> arr(n, res, m)
            is JSONObject -> for (k in n.keys()) { val v = n.opt(k); if (k in m && v is JSONObject) bag.add(idOf(v)) else inElement(v, bag, res, m) }
        }
    }
    private fun arr(a: JSONArray, res: MutableList<String>, m: Set<String>) {
        val mine = ArrayList<String>()
        for (i in 0 until a.length()) { val bag = ArrayList<String>(); inElement(a.opt(i), bag, res, m); bag.sort(); mine.addAll(bag) }
        if (mine.isNotEmpty()) res.add(mine.joinToString(","))
    }
    private fun cfgOf(c: JSONObject) = Config(
        keywords = strs(c.getJSONArray("keywords")), hideChannels = strs(c.getJSONArray("hideChannels")),
        showKeywords = strs(c.getJSONArray("showKeywords")), showChannels = strs(c.getJSONArray("showChannels")),
        hideShorts = false, hideMixes = c.getBoolean("hideMixes"), hidePlaylist = c.getBoolean("hidePlaylist"), hideInaptShelves = false)

    @Test fun everyModeVectorKeepsExactlyTheSurvivingCardsInOrder() {
        val vs = vec.getJSONArray("vectors"); val removing = HashMap<String, Int>()
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); val c = v.getJSONObject("cfg")
            val tag = "${v.getString("file")} seed=${v.getInt("seed")} mode=${v.getString("mode")} cfg=$c"
            FilterConfig.update(cfgOf(c))
            val out = JsonFilter.process(load(v.getString("file")))
            val parsed = try { JSONObject(out) } catch (e: Exception) { fail("$tag: output is not valid JSON: ${e.message}"); return }
            assertEquals(tag, strs(v.getJSONArray("expected")).sorted(), owned(parsed, model))
            if (v.getInt("removed") > 0) removing[v.getString("mode")] = (removing[v.getString("mode")] ?: 0) + 1
        }
        for (m in strs(vec.getJSONArray("modes"))) assertTrue("mode $m must remove something in some vector (${removing[m]})", (removing[m] ?: 0) >= 3)
    }

    /** every card kind the task names must really be present in the corpus (real or synthetic), else the vectors prove nothing about it */
    @Test fun corpusCoversTheNamedCardKinds() {
        val seen = HashSet<String>(); val files = vec.getJSONArray("files")
        for (i in 0 until files.length()) { val k = files.getJSONObject(i).getJSONObject("kinds"); for (n in k.keys()) seen.add(n) }
        for (kind in listOf("channelVideoPlayerRenderer", "channelFeaturedVideoRenderer", "gridPlaylistRenderer", "compactRadioRenderer", "gridChannelRenderer", "channelRenderer", "compactChannelRenderer", "lockupViewModel"))
            assertTrue("kind $kind in corpus", kind in seen)
        assertTrue("one real file carries channelVideoPlayerRenderer", load("real-ch-MKBHD").contains("\"channelVideoPlayerRenderer\""))
        assertTrue("one real file carries a PLAYLIST lockup", load("real-ch-3Blue1Brown").contains("LOCKUP_CONTENT_TYPE_PLAYLIST"))
    }

    /**
     * playlistRenderer, compactPlaylistRenderer and radioRenderer are not in JsonFilter.VIDEO_KEYS, and their branch in shouldRemove only looks at hidePlaylist/hideMixes
     * (read from the source, not run). With both flags off a hide keyword in their title should still hide them. PREDICTED RED by reading, not demonstrated.
     * If the owner decides these kinds are flag-only on purpose, delete this test and say so in docs/KNOWN_LIMITS.md.
     */
    @Test fun hideKeywordAlsoHidesPlaylistAndRadioCardsWhenTheirFlagIsOff() {
        val vs = vec.getJSONArray("unkeyedVectors"); val src = load(vec.getString("unkeyedFile"))
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); FilterConfig.update(cfgOf(v.getJSONObject("cfg")))
            val parsed = JSONObject(JsonFilter.process(src))
            assertEquals("unkeyed seed=${v.getInt("seed")} cfg=${v.getJSONObject("cfg")}", strs(v.getJSONArray("expected")).sorted(), owned(parsed, unkeyed))
        }
    }

    @Test fun modesCorpusHasNoVisitorToken() {
        val files = vec.getJSONArray("files")
        for (i in 0 until files.length()) assertFalse(files.getJSONObject(i).getString("file"), Regex("\"visitorData\":\"(?!SCRUBBED)").containsMatchIn(load(files.getJSONObject(i).getString("file"))))
        assertFalse(Regex("\"visitorData\":\"(?!SCRUBBED)").containsMatchIn(load(vec.getString("unkeyedFile"))))
    }
}
