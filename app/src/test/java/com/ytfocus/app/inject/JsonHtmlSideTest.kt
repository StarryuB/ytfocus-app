package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-html-side. NOT COMPILED, NOT RUN (gradle gate). RED-first is not possible without a run: these are new invariants, a failure is a finding.
 * The HTML path: PageInjector.filterEmbeddedCounted rewrites the ytInitialData literal of the 4 committed mobile wire pages (tests/dom-regression/fixtures/wire, visitorData scrubbed).
 * Vectors (tests/fixtures/json-html-vectors.json.gz, from tests/dom-regression/corpus-html-gen.mjs, plain JS oracle) cover hideShorts, hide keywords ("plain" and "="), hideChannels,
 * hidePlaylist, Show-only keywords/channels, each with exemptShow on and off, and hideEndscreen with the filter running or not (decision 12:32: keyword-gated, docs/KNOWN_LIMITS.md).
 * (desk-search 43 cards: 17 videoRenderer, 25 shorts, 1 channelRenderer; desk-watch 32: 20 lockup, 12 endScreenVideoRenderer, real endScreen: added by lane json-desktop-html; desktop pages carry ytInitialData as a bare object literal.)
 * The 4 mobile pages hold 8 compactPlaylistRenderer (mob-channel), 31 cards (mob-search: 10 videoWithContext, 20 shorts, 1 compactChannel), 29 (mob-watch: 12 videoWithContext, 5 shorts, 12 endScreenVideoRenderer);
 * mob-home has no card (only the endScreen check applies to it). 
 */
class JsonHtmlSideTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun gzBytes(p: String) = GZIPInputStream(File(p).inputStream()).readBytes()
    private val vec = JSONObject(gzBytes("../tests/fixtures/json-html-vectors.json.gz").toString(Charsets.UTF_8))
    private fun strs(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private val model: Set<String> = strs(vec.getJSONArray("model")).toSet()
    private val pages = HashMap<String, String>()
    private fun page(p: String) = pages.getOrPut(p) { gzBytes("../tests/dom-regression/fixtures/wire/$p.html.gz").toString(Charsets.UTF_8) }
    private val idRe = Regex("\"videoId\":\"([^\"]+)\"")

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
    /** ytInitialData of a page: mobile pages carry a quoted JS string literal, desktop pages a bare object literal */
    private fun dataOf(html: String): JSONObject {
        val m = Regex("ytInitialData\\s*=\\s*(['{])").find(html)!!
        val q = m.range.last
        if (html[q] == '{') return JSONObject(org.json.JSONTokener(html.substring(q)).nextValue().toString())
        var k = q + 1
        while (html[k] != '\'') { if (html[k] == '\\') k++; k++ }
        return JSONObject(JsLiteral.decode(html.substring(q + 1, k))!!)
    }
    private fun cfgOf(c: JSONObject) = Config(
        keywords = strs(c.getJSONArray("keywords")), hideChannels = strs(c.getJSONArray("hideChannels")),
        showKeywords = strs(c.getJSONArray("showKeywords")), showChannels = strs(c.getJSONArray("showChannels")),
        hideShorts = c.getBoolean("hideShorts"), hideMixes = c.getBoolean("hideMixes"), hidePlaylist = c.getBoolean("hidePlaylist"), hideInaptShelves = c.getBoolean("hideInaptShelves"),
        disableAutoplay = false, hideEndscreen = false)

    @Test fun htmlVectorsKeepExactlyTheSurvivingCardsInInitialData() {
        val vs = vec.getJSONArray("vectors"); val removing = HashMap<String, Int>()
        for (i in 0 until vs.length()) {
            val v = vs.getJSONObject(i); val c = v.getJSONObject("cfg")
            val tag = "${v.getString("page")} mode=${v.getString("mode")} exemptShow=${v.getBoolean("exempt")} cfg=$c"
            FilterConfig.update(cfgOf(c))
            val html = page(v.getString("page"))
            val out = PageInjector.filterEmbeddedCounted(html, v.getBoolean("exempt")) {}
            val parsed = try { dataOf(out) } catch (e: Exception) { fail("$tag: ytInitialData is not valid JSON: ${e.message}"); return }
            assertEquals(tag, strs(v.getJSONArray("expected")).sorted(), owned(parsed))
            if (v.getInt("removed") > 0) removing[v.getString("mode")] = (removing[v.getString("mode")] ?: 0) + 1
        }
        for (m in listOf("hideShorts", "kw", "showOnly", "showChannel", "hideChannel", "kwWord")) assertTrue("mode $m must remove something in some vector (${removing[m]})", (removing[m] ?: 0) >= 1)
        for (m in listOf("showOnlyExempt", "showChannelExempt", "hidePlaylistExempt")) assertNull("exemptShow mode $m must remove nothing", removing[m])
    }

    /** hideEndscreen on the HTML path: the ytInitialData endScreen goes only when the keyword-side filter runs (caller gate needsJsonFilter, decision 12:32). Fingerprint compare: nothing else changes. */
    @Test fun endScreenInInitialDataFollowsTheSameGateAsTheFetchPath() {
        val es = vec.getJSONArray("endscreen")
        for (i in 0 until es.length()) {
            val e = es.getJSONObject(i); val tag = "${e.getString("page")} hideEndscreen=${e.getBoolean("hideEndscreen")} keyed=${e.getBoolean("keyed")}"
            FilterConfig.update(Config(hideEndscreen = e.getBoolean("hideEndscreen"), keywords = if (e.getBoolean("keyed")) listOf("zzqabsent") else emptyList(),
                hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false, disableAutoplay = false))
            val out = PageInjector.filterEmbeddedCounted(page(e.getString("page")), false) {}
            val root = dataOf(out)
            assertEquals("$tag fingerprint", fpOf(e.getJSONObject("expectedFp")), fp(root))
            if (e.getBoolean("hadEndScreen")) assertEquals("$tag endScreen present", !e.getBoolean("endScreenGone"), root.getJSONObject("playerOverlays").getJSONObject("playerOverlayRenderer").has("endScreen"))
        }
    }

    @Test fun htmlPagesAreScrubbed() {
        assertTrue("generator saw an unscrubbed visitorData", vec.getBoolean("scrubbed"))
        for (p in listOf("mob-channel", "mob-home", "mob-search", "mob-watch", "desk-search", "desk-watch")) assertFalse(p, Regex("(visitorData|VISITOR_DATA)(\"|\\\\x22):(\"|\\\\x22)(?!SCRUBBED)").containsMatchIn(page(p)) || Regex("(remoteHost\":\"|[?&]ip=)(?!192\\.0\\.2\\.1)\\d").containsMatchIn(page(p)))
    }
}
