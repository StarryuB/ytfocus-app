package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * lane json-shorts-audit. NOT COMPILED, NOT RUN (gradle gate). RED / GREEN "by reading": the node MODEL in corpus-shorts-gen.mjs (transcribed from JsonFilter before this lane's fix) predicts
 * 10 leftover Shorts url "/shorts/..." in api-mob-search (mobile search ships 10 Shorts as videoWithContextRenderer with navigationEndpoint.reelWatchEndpoint, not as shortsLockupViewModel).
 * Expectation is independent of JsonFilter: with hideShorts on and every other rule off, no "/shorts/" url may stay in any of the 11 real answers, and the non-Shorts
 * videoWithContextRenderer cards (9 in api-mob-search) must stay. Vectors: tests/fixtures/json-shorts-vectors.json.gz (tests/dom-regression/corpus-shorts-gen.mjs).
 * Parsed output is counted, not the text: Android's org.json writes "\/" for "/".
 */
class JsonShortsAuditTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun gz(p: String) = GZIPInputStream(File(p).inputStream()).readBytes().toString(Charsets.UTF_8)
    private val vec = JSONObject(gz("../tests/fixtures/json-shorts-vectors.json.gz")).getJSONArray("files")

    private fun shortsUrls(n: Any?): Int = when (n) {
        is JSONArray -> (0 until n.length()).sumOf { shortsUrls(n.opt(it)) }
        is JSONObject -> n.keys().asSequence().sumOf { k -> val v = n.opt(k); (if (k == "url" && v is String && v.startsWith("/shorts/")) 1 else 0) + shortsUrls(v) }
        else -> 0
    }
    private fun vwc(n: Any?): Int = when (n) {
        is JSONArray -> (0 until n.length()).sumOf { vwc(n.opt(it)) }
        is JSONObject -> n.keys().asSequence().sumOf { k -> (if (k == "videoWithContextRenderer") 1 else 0) + vwc(n.opt(k)) }
        else -> 0
    }
    private fun cfg(shorts: Boolean) = Config(hideShorts = shorts, hideMixes = false, hidePlaylist = false, hideInaptShelves = false, keywords = emptyList(), hideChannels = emptyList())

    @Test fun hideShortsLeavesNoShortsUrlInAnyRealAnswer() {
        for (i in 0 until vec.length()) {
            val v = vec.getJSONObject(i); val f = v.getString("file")
            val text = gz("../tests/fixtures/json-corpus/$f.json.gz")
            assertEquals("$f: shorts urls in the capture", v.getInt("shortsUrlsBefore"), shortsUrls(JSONObject(text)))
            FilterConfig.update(cfg(true))
            val out = JSONObject(JsonFilter.process(text))
            assertEquals("$f: Shorts left after hideShorts", 0, shortsUrls(out))
            val forms = v.getJSONObject("forms")
            assertEquals("$f: non-Shorts videoWithContextRenderer cards must stay", v.getInt("videoWithContextKept"), vwc(out))
            assertTrue("$f: forms listed", forms.length() > 0)
        }
    }

    /** WEAK EVIDENCE, BUILT: no capture has richItemRenderer>videoWithContextRenderer. The 19 real videoWithContextRenderer cards of api-mob-search (10 Shorts, 9 videos) are wrapped by hand in
     *  richItemRenderer.content, the shape the home feed uses for other cards. RED by reading before the fix (the richItem branch only checked SHORTS_KEYS): 10 Shorts stay. */
    private fun wrappedCards(): Pair<String, Int> {
        val src = JSONObject(gz("../tests/fixtures/json-corpus/api-mob-search.json.gz"))
        val cards = ArrayList<JSONObject>()
        fun walk(n: Any?) { when (n) {
            is JSONArray -> for (i in 0 until n.length()) walk(n.opt(i))
            is JSONObject -> for (k in n.keys()) { val v = n.opt(k); if (k == "videoWithContextRenderer" && v is JSONObject) cards.add(v); walk(v) } } }
        walk(src)
        val arr = JSONArray(); for (c in cards) arr.put(JSONObject().put("richItemRenderer", JSONObject().put("content", JSONObject().put("videoWithContextRenderer", c))))
        return JSONObject().put("contents", arr).toString() to cards.size
    }
    @Test fun hideShortsRemovesReelCardsWrappedInRichItem() {
        val (text, n) = wrappedCards()
        assertEquals("cards in api-mob-search", 19, n)
        FilterConfig.update(cfg(true))
        val out = JSONObject(JsonFilter.process(text))
        assertEquals("Shorts left in richItem wrappers", 0, shortsUrls(out))
        assertEquals("non-Shorts cards must stay", 9, vwc(out))
    }
    @Test fun richItemWrappedReelCardsStayWhenHideShortsIsOff() {
        val (text, n) = wrappedCards()
        FilterConfig.update(cfg(false))
        assertEquals(n, vwc(JSONObject(JsonFilter.process(text))))
    }

    @Test fun hideShortsOffKeepsEveryShortsUrl() {
        for (i in 0 until vec.length()) {
            val v = vec.getJSONObject(i); val f = v.getString("file")
            val text = gz("../tests/fixtures/json-corpus/$f.json.gz")
            FilterConfig.update(cfg(false))
            assertEquals("$f: switch off must not touch Shorts", v.getInt("shortsUrlsBefore"), shortsUrls(JSONObject(JsonFilter.process(text))))
        }
    }
}
