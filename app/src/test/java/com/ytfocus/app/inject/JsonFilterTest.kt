package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class JsonFilterTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun video(title: String, channel: String = "Chan") =
        """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$channel"}]}}}"""

    private fun run(cfg: Config, json: String): String {
        FilterConfig.update(cfg)
        return JsonFilter.process(json)
    }

    @Test fun normStripsDiacriticsAndD() {
        assertEquals("dao nhac", JsonFilter.norm("  Đạo   Nhạc "))
    }

    @Test fun modes() {
        assertTrue(JsonFilter.Kw("nhac").matches("hay nhac hay"))
        assertTrue(JsonFilter.Kw("=nhac").matches("hay nhac hay"))
        assertFalse(JsonFilter.Kw("=nhac").matches("nhacs"))
        assertTrue(JsonFilter.Kw("^hay").matches("hay nhac"))
        assertFalse(JsonFilter.Kw("^nhac").matches("hay nhac"))
    }

    @Test fun removesBlockedKeepsOthers() {
        val j = """{"contents":[${video("Nhạc lofi")},${video("Python tutorial")}]}"""
        val out = JSONObject(run(Config(keywords = listOf("nhac"), hideShorts = false, hideMixes = false, hidePlaylist = false), j))
        val arr = out.getJSONArray("contents")
        assertEquals(1, arr.length())
        assertTrue(arr.toString().contains("Python"))
    }

    @Test fun matchesChannelName() {
        val j = """{"contents":[${video("Hello", "Sơn Tùng")}]}"""
        val out = JSONObject(run(Config(keywords = listOf("son tung"), hideShorts = false), j))
        assertEquals(0, out.getJSONArray("contents").length())
    }

    @Test fun emptyPhraseKeywordsBlockNothing() {
        val j = """{"contents":[${video("Python tutorial")}]}"""
        for (kw in listOf("=", "^", "\u0301")) {
            val out = JSONObject(run(Config(keywords = listOf(kw), hideShorts = false), j))
            assertEquals("kw '$kw' must not block everything", 1, out.getJSONArray("contents").length())
        }
    }

    @Test fun shortsRemovedInRichItem() {
        val j = """{"contents":[{"richItemRenderer":{"content":{"reelItemRenderer":{"headline":{"simpleText":"x"}}}}},${video("ok")}]}"""
        val out = JSONObject(run(Config(hideShorts = true), j))
        assertEquals(1, out.getJSONArray("contents").length())
    }

    @Test fun invalidJsonReturnedUnchanged() {
        assertEquals("not json", run(Config(keywords = listOf("a")), "not json"))
    }

    @Test fun isTargetEdges() {
        assertTrue(FilterConfig.isTarget("m.youtube.com"))
        assertTrue(FilterConfig.isTarget("YouTube.com"))
        assertTrue(FilterConfig.isTarget("www.youtube.com."))
        assertFalse(FilterConfig.isTarget("notyoutube.com"))
        assertFalse(FilterConfig.isTarget("youtube.com.evil.example"))
    }
}
