package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-filter-corpus. NOT COMPILED, NOT RUN (gradle gate). RED-first is not possible without a run: these are new invariants, a failure is a finding.
 * 7 real unauthenticated youtubei answers (tests/fixtures/json-corpus, visitorData scrubbed) x 24 seeded keyword sets (tests/fixtures/json-corpus-vectors.json,
 * made by tests/dom-regression/corpus-vectors-gen.mjs). The oracle is plain JS in the generator (title/channel text of 6 card kinds, norm = NFKD + strip marks + lowercase,
 * plain "contains" match) and shares no code with JsonFilter. Expected = for every array, the ids of the modeled cards it owns that do NOT match, in order.
 * Invariants per vector: output is valid JSON; the surviving cards are exactly the non-matching ones (none lost, none extra); their order inside each array is kept;
 * with no card matching the answer keeps every card.
 * The vectors call process() with only keywords on (Shorts, Mixes, playlists, inapt shelves off), so other rules cannot remove modeled cards.
 */
class JsonCorpusTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val vec = JSONObject(File("../tests/fixtures/json-corpus-vectors.json").readText(Charsets.UTF_8))
    private val model: Set<String> = vec.getJSONArray("model").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
    private val idRe = Regex("\"videoId\":\"([^\"]+)\"")
    private val corpus = HashMap<String, String>()
    private fun load(f: String) = corpus.getOrPut(f) { GZIPInputStream(File("../tests/fixtures/json-corpus/$f.json.gz").inputStream()).readBytes().toString(Charsets.UTF_8) }

    private fun idOf(c: JSONObject): String {
        val ids = idRe.findAll(c.toString()).map { it.groupValues[1] }.toSortedSet()
        return if (ids.isNotEmpty()) ids.first() else c.optString("contentId").ifEmpty { c.optString("entityId") }
    }
    /** ids of modeled cards owned by the nearest enclosing array, one entry per array that owns any; sorted (same function as owned() in the generator) */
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

    private fun cfg(kws: List<String>) = Config(keywords = kws, hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false)

    @Test fun everyVectorKeepsExactlyTheNonMatchingCardsInOrder() {
        val vs = vec.getJSONArray("vectors"); var withRemovals = 0
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); val kws = (0 until v.getJSONArray("keywords").length()).map { v.getJSONArray("keywords").getString(it) }
            val tag = "${v.getString("file")} seed=${v.getInt("seed")} kw=$kws"
            FilterConfig.update(cfg(kws))
            val out = JsonFilter.process(load(v.getString("file")))
            val parsed = try { JSONObject(out) } catch (e: Exception) { fail("$tag: output is not valid JSON: ${e.message}"); return }
            val exp = (0 until v.getJSONArray("expected").length()).map { v.getJSONArray("expected").getString(it) }.sorted()
            assertEquals(tag, exp, owned(parsed))
            if (v.getInt("removed") > 0) withRemovals++
        }
        assertTrue("the vectors must remove something in most runs ($withRemovals)", withRemovals > vs.length() / 2)
    }
    @Test fun noKeywordKeepsEveryCardAndIsValidJson() {
        FilterConfig.update(cfg(listOf("zzzqqqxxx")))
        val files = vec.getJSONArray("files")
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i); val src = load(f.getString("file"))
            val out = JsonFilter.process(src)
            assertEquals(f.getString("file"), owned(JSONObject(src)), owned(JSONObject(out)))
        }
    }
    @Test fun corpusHasNoVisitorToken() {
        for (i in 0 until vec.getJSONArray("files").length()) {
            val s = load(vec.getJSONArray("files").getJSONObject(i).getString("file"))
            assertFalse(Regex("\"visitorData\":\"(?!SCRUBBED)").containsMatchIn(s))
        }
    }
}
