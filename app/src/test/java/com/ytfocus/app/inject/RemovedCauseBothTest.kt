package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/* Item B (the owner 2026-12-10): one card can be dropped by a hide keyword AND by falling outside the Show-only topic.
   The two checks used to short-circuit each other, so "both" was unreachable and the empty-state page always blamed
   the keyword filter. This test drives the real JsonFilter and reads the ytfRemovedCause it writes. */
class RemovedCauseBothTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun video(title: String, channel: String = "Chan") =
        """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"$channel"}]}}}"""

    /* the cause is written on the first document only (markRemoved) */
    private fun cause(cfg: Config, json: String): String {
        FilterConfig.update(cfg)
        return JSONObject(JsonFilter.processChecked(json, exemptShow = false, markRemoved = true).text).optString("ytfRemovedCause", "")
    }

    @Test fun keywordAndTopicTogetherSayBoth() {
        val j = """{"contents":[${video("Nhạc lofi")}]}"""
        assertEquals("both", cause(Config(keywords = listOf("nhac"), showKeywords = listOf("python")), j))
    }

    @Test fun keywordAloneSaysKeyword() {
        val j = """{"contents":[${video("Nhạc lofi")}]}"""
        assertEquals("kw", cause(Config(keywords = listOf("nhac")), j))
    }

    @Test fun topicAloneSaysTopic() {
        val j = """{"contents":[${video("Python tutorial")}]}"""
        assertEquals("topic", cause(Config(showKeywords = listOf("kotlin")), j))
    }

    @Test fun theBlockerRecordsBothFlags() {
        val bl = JsonFilter.Blocker(Config(keywords = listOf("nhac"), showKeywords = listOf("python")))
        assertTrue(bl.blocks(JsonFilter.norm("Nhạc lofi"), JsonFilter.norm("Chan")))   /* the walk normalises before calling blocks() */
        assertTrue("keyword flag", bl.kwHit)
        assertTrue("topic flag", bl.topicHit)
    }
}
