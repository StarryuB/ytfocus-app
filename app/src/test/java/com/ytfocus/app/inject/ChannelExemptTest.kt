package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

class ChannelExemptTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun video(title: String) =
        """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}"""
    private val json = """{"contents":[${video("Kotlin tutorial")},${video("Cooking pho")}]}"""
    private val cfg = Config(showKeywords = listOf("kotlin"))

    @Test fun channelPaths() {
        assertTrue(JsonFilter.isChannelPath("/@GoogleDevelopers/videos"))
        assertTrue(JsonFilter.isChannelPath("/channel/UC123"))
        assertTrue(JsonFilter.isChannelPath("/c/Name"))
        assertFalse(JsonFilter.isChannelPath("/results?search_query=a"))
        assertFalse(JsonFilter.isChannelPath("/watch?v=x"))
        assertFalse(JsonFilter.isChannelPath("/"))
    }
    @Test fun showOnlyAppliesNormally() {
        FilterConfig.update(cfg)
        val out = JsonFilter.process(json)
        assertTrue(out.contains("Kotlin")); assertFalse(out.contains("Cooking"))
    }
    @Test fun showOnlyExemptOnChannelPage() {
        FilterConfig.update(cfg)
        val out = JsonFilter.process(json, exemptShow = true)
        assertTrue(out.contains("Kotlin")); assertTrue(out.contains("Cooking"))
    }
    @Test fun hideStillAppliesOnChannelPage() {
        FilterConfig.update(Config(keywords = listOf("cooking"), showKeywords = listOf("kotlin")))
        val out = JsonFilter.process(json, exemptShow = true)
        assertTrue(out.contains("Kotlin")); assertFalse(out.contains("Cooking"))
    }
    @Test fun toggleDefaultsOnAndRoundTrips() {
        assertTrue("a channel page is filtered in Show-only mode by default (the owner, 2026-12-05)", Config().showOnChannels)
        assertFalse(Config.valueOf(Config.with(Config(), "showOnChannels", false), "showOnChannels"))
        assertTrue(Config().toJson().contains("\"showOnChannels\":true"))
    }
}
