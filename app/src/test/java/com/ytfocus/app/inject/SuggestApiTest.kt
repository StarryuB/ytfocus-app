package com.ytfocus.app.inject

import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane player-endpoint. NOT COMPILED, NOT RUN (gradle gate).
 * Real search-box suggest answer (unauthenticated GET, 2026-12-07): tests/fixtures/suggest-real.json, 14 suggestions for "blen".
 * youtubei/v1/search/get_search_suggestions answers 404 on the web today, so the searchSuggestionRenderer rule never saw a real answer; this one is the live path.
 * RED before the fix: processSuggest does not exist (compile error), and Http1 only routed /youtubei/ answers to the JSON filter.
 */
class SuggestApiTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val real get() = File("../tests/fixtures/suggest-real.json").readText(Charsets.UTF_8)
    private fun items(j: String): List<String> { val l = JSONArray(j).getJSONArray(1); return (0 until l.length()).map { l.getJSONArray(it).getString(0) } }

    @Test fun fixtureShape() { assertEquals(14, items(real).size); assertEquals("blen", JSONArray(real).getString(0)) }
    @Test fun hideKeywordDropsMatchingSuggestions() {
        FilterConfig.update(Config(keywords = listOf("tutorial")))
        val out = items(JsonFilter.processSuggest(real))
        assertEquals(11, out.size); assertTrue(out.none { it.contains("tutorial") }); assertTrue("blender" in out)
        assertEquals("the trailing options object stays", 1, JSONArray(JsonFilter.processSuggest(real)).getJSONObject(2).getInt("k"))
    }
    @Test fun noKeywordIdentical() { FilterConfig.update(Config()); assertEquals(real, JsonFilter.processSuggest(real)) }
    @Test fun nonMatchingKeywordIdentical() { FilterConfig.update(Config(keywords = listOf("zzzzqqq"))); assertEquals(real, JsonFilter.processSuggest(real)) }
    @Test fun showOnlyAndChannelRulesDoNotApply() {
        FilterConfig.update(Config(showKeywords = listOf("piano"), hideChannels = listOf("blender")))
        assertEquals(real, JsonFilter.processSuggest(real))
    }
    @Test fun otherShapesUntouched() {
        FilterConfig.update(Config(keywords = listOf("tutorial")))
        for (t in listOf("{\"a\":1}", "[\"q\"]", "not json", "[\"q\",[\"flat tutorial\"]]")) assertEquals(t, JsonFilter.processSuggest(t))
    }
    @Test fun pathRouting() {
        assertTrue(JsonFilter.isSuggestPath("/complete/search?client=youtube&ds=yt&q=blen"))
        assertFalse(JsonFilter.isSuggestPath("/results?search_query=blen"))
        assertTrue(JsonFilter.isApiPath("/youtubei/v1/next?key=x")); assertTrue(JsonFilter.isApiPath("/complete/search?q=a")); assertFalse(JsonFilter.isApiPath("/watch?v=x"))
    }
    @Test fun http1RoutesSuggestToTheFilter() {
        val src = File("src/main/java/com/ytfocus/app/proxy/Http1.kt").readText().replace(Regex("\\s+"), "")
        assertTrue(src.contains("JsonFilter.processSuggest(asText)"))
        assertFalse("no raw /youtubei/ routing left on reqLine", src.contains("reqLine.substringBefore(\"HTTP\").contains(\"/youtubei/\")"))
    }
}
