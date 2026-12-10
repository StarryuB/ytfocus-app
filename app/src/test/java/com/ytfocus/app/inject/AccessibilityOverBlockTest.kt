package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Keywords must match title + channel only (spec, and mirror of injection.js cardBlocked).
 *  View-count / duration text in accessibility labels must never trigger a block. */
class AccessibilityOverBlockTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(cfg: Config, json: String): String {
        FilterConfig.update(cfg)
        return JsonFilter.process(json)
    }
    @Test fun viewCountInAccessibilityLabelDoesNotBlock() {
        val j = """{"contents":[{"videoRenderer":{"title":{"runs":[{"text":"Python tutorial"}]},""" +
            """"ownerText":{"runs":[{"text":"Chan"}]},""" +
            """"accessibility":{"accessibilityData":{"label":"Python tutorial by Chan - 1,2 triệu lượt xem - nhạc hay"}}}}]}"""
        val out = JSONObject(run(Config(keywords = listOf("nhac"), hideShorts = false, hideMixes = false, hidePlaylist = false), j))
        assertEquals("keyword only in accessibility label must not block", 1, out.getJSONArray("contents").length())
    }
    @Test fun metadataViewCountDoesNotBlock() {
        val j = """{"contents":[{"lockupViewModel":{"metadata":{"lockupMetadataViewModel":{"title":{"content":"Python tutorial"}},},""" +
            """"overlayMetadata":{"primaryText":{"content":"Python tutorial"},"secondaryText":{"content":"Chan - 1 N lượt xem nhạc"}}}}]}"""
        val out = JSONObject(run(Config(keywords = listOf("nhac"), hideShorts = false, hideMixes = false, hidePlaylist = false), j))
        assertEquals("keyword only in view-count text must not block", 1, out.getJSONArray("contents").length())
    }
}
