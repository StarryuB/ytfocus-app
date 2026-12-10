package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-corpus-flags. NOT COMPILED, NOT RUN (gradle gate). RED-first is not possible without a run: these are new invariants, a failure is a finding.
 * hideShorts, hideInaptShelves, exemptShow, hideEndscreen and the universalWatchCard Mix hero over the json-corpus files; vectors from
 * tests/dom-regression/corpus-flags-gen.mjs (plain JS oracle; the section/shelf/shorts rules are transcribed from reading JsonFilter, the INAPT phrase list from INAPT_SHELF_SRC).
 * synthetic-shelves and synthetic-watchcard are hand-built shapes, not captures.
 */
class JsonFlagsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun gz(p: String) = GZIPInputStream(File(p).inputStream()).readBytes().toString(Charsets.UTF_8)
    private val vec = JSONObject(gz("../tests/fixtures/json-corpus-flags-vectors.json.gz"))
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private val model: Set<String> = strs(vec.getJSONArray("model")).toSet()
    private val idRe = Regex("\"videoId\":\"([^\"]+)\"")
    private val corpus = HashMap<String, String>()
    private fun load(f: String) = corpus.getOrPut(f) { gz("../tests/fixtures/json-corpus/$f.json.gz") }
    private val sectionKeys = setOf("richSectionRenderer", "richShelfRenderer", "gridShelfViewModel", "shelfRenderer")

    private fun idOf(c: JSONObject): String {
        val ids = idRe.findAll(c.toString()).map { it.groupValues[1] }.toSortedSet()
        if (ids.isNotEmpty()) return ids.first()
        for (k in listOf("contentId", "entityId", "channelId", "playlistId")) { val v = c.optString(k); if (v.isNotEmpty()) return v }
        return ""
    }
    private fun owned(doc: Any?): List<String> { val res = ArrayList<String>(); inElement(doc, ArrayList(), res); return res.sorted() }
    private fun inElement(n: Any?, bag: MutableList<String>, res: MutableList<String>) {
        when (n) {
            is JSONArray -> arr(n, res)
            is JSONObject -> for (k in n.keys()) { val v = n.opt(k); if (k in model && v is JSONObject) bag.add(idOf(v)) else inElement(v, bag, res) }
        }
    }
    private fun arr(a: JSONArray, res: MutableList<String>) {
        val mine = ArrayList<String>()
        for (i in 0 until a.length()) { val bag = ArrayList<String>(); inElement(a.opt(i), bag, res); bag.sort(); mine.addAll(bag) }
        if (mine.isNotEmpty()) res.add(mine.joinToString(","))
    }
    /** fingerprint of every key and string value (numbers, booleans, null only counted); same function as fp() in the generator: FNV-1a 32 over UTF-16 units of the sorted "k:key" / "s:value" items */
    private fun fp(doc: Any?): Triple<Int, Int, Long> {
        val items = ArrayList<String>(); var other = 0
        fun w(n: Any?) {
            when (n) {
                is JSONArray -> for (i in 0 until n.length()) w(n.opt(i))
                is JSONObject -> for (k in n.keys()) { items.add("k:$k"); w(n.opt(k)) }
                is String -> items.add("s:$n")
                else -> other++
            }
        }
        w(doc); items.sort()
        var h = 0x811c9dc5L
        for (s in items) { for (ch in s) { h = h xor ch.code.toLong(); h = (h * 16777619L) and 0xffffffffL }; h = (h * 16777619L) and 0xffffffffL }
        return Triple(items.size, other, h)
    }
    private fun fpOf(o: JSONObject) = Triple(o.getInt("n"), o.getInt("other"), o.getLong("h"))
    private fun cfgOf(c: JSONObject) = Config(
        keywords = strs(c.getJSONArray("keywords")), hideChannels = strs(c.getJSONArray("hideChannels")),
        showKeywords = strs(c.getJSONArray("showKeywords")), showChannels = strs(c.getJSONArray("showChannels")),
        hideShorts = c.getBoolean("hideShorts"), hideMixes = c.getBoolean("hideMixes"), hidePlaylist = c.getBoolean("hidePlaylist"), hideInaptShelves = c.getBoolean("hideInaptShelves"))

    @Test fun hideShortsKeywordsAndExemptShowVectors() {
        val vs = vec.getJSONArray("vectors"); val removing = HashMap<String, Int>()
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); val c = v.getJSONObject("cfg")
            val tag = "${v.getString("file")} seed=${v.getInt("seed")} mode=${v.getString("mode")} exemptShow=${v.getBoolean("exempt")} cfg=$c"
            FilterConfig.update(cfgOf(c))
            val out = JsonFilter.process(load(v.getString("file")), v.getBoolean("exempt"))
            val parsed = try { JSONObject(out) } catch (e: Exception) { fail("$tag: output is not valid JSON: ${e.message}"); return }
            assertEquals(tag, strs(v.getJSONArray("expected")).sorted(), owned(parsed))
            if (v.getInt("removed") > 0) removing[v.getString("mode")] = (removing[v.getString("mode")] ?: 0) + 1
        }
        for (m in listOf("shorts", "shortsKw", "exempt", "shortsExempt")) assertTrue("mode $m must remove something in some vector (${removing[m]})", (removing[m] ?: 0) >= 3)
    }

    @Test fun inaptShelfVectors() {
        val vs = vec.getJSONArray("shelfVectors"); val src = load("synthetic-shelves"); var removing = 0
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); val c = v.getJSONObject("cfg"); val tag = "synthetic-shelves seed=${v.getInt("seed")} cfg=$c"
            FilterConfig.update(cfgOf(c))
            val parsed = JSONObject(JsonFilter.process(src))
            assertEquals(tag, strs(v.getJSONArray("expected")).sorted(), owned(parsed))
            if (v.getInt("removed") > 0) removing++
        }
        assertTrue("shelf vectors must remove something ($removing)", removing >= 6)
    }

    /** hideEndscreen needs the JSON filter to run (a keyword switch on): decision 12:32, docs/KNOWN_LIMITS.md. Output compared by key/string fingerprint, not by text. */
    @Test fun endScreenIsDroppedOnlyWhenHideEndscreenAndTheFilterRuns() {
        val es = vec.getJSONArray("endscreen")
        for (i in 0 until es.length()) {
            val e = es.getJSONObject(i); val tag = "${e.getString("file")} hideEndscreen=${e.getBoolean("hideEndscreen")} keyed=${e.getBoolean("keyed")}"
            FilterConfig.update(Config(hideEndscreen = e.getBoolean("hideEndscreen"), keywords = if (e.getBoolean("keyed")) listOf("zzqabsent") else emptyList(),
                hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false, disableAutoplay = false))
            val out = JsonFilter.processCounted(load(e.getString("file")), false, {}, {})
            val root = JSONObject(out)
            assertEquals("$tag endScreen present", !e.getBoolean("endScreenGone"), root.getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").has("endScreen"))
            assertEquals("$tag fingerprint (nothing else changed)", fpOf(e.getJSONObject("expectedFp")), fp(root))
        }
    }

    /** universalWatchCardRenderer: with hideMixes only a callToAction hero whose playlistId starts with RD is dropped; the card stays; exemptShow does not change it. */
    @Test fun watchCardMixHeroGoesOnlyWithHideMixes() {
        val ws = vec.getJSONArray("watchcard"); val src = load("synthetic-watchcard")
        for (i in 0 until ws.length()) {
            val w = ws.getJSONObject(i); val tag = "hideMixes=${w.getBoolean("hideMixes")} exempt=${w.getBoolean("exempt")}"
            FilterConfig.update(Config(hideMixes = w.getBoolean("hideMixes"), hideShorts = false, hidePlaylist = false, hideInaptShelves = false))
            val root = JSONObject(JsonFilter.process(src, w.getBoolean("exempt")))
            assertEquals("$tag fingerprint", fpOf(w.getJSONObject("expectedFp")), fp(root))
            assertEquals("$tag heroes left", w.getInt("heroesLeft"), Regex("watchCardHeroVideoRenderer").findAll(root.toString()).count())
        }
    }

    @Test fun flagsCorpusHasNoVisitorToken() {
        for (f in listOf("synthetic-shelves", "synthetic-watchcard")) assertFalse(f, Regex("\"visitorData\":\"(?!SCRUBBED)").containsMatchIn(load(f)))
    }
}
