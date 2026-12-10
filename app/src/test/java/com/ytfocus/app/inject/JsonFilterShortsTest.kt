package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Shorts shelf handling in youtubei JSON (lane shorts-home). */
class JsonFilterShortsTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(cfg: Config, json: String): String { FilterConfig.update(cfg); return JsonFilter.process(json) }
    private fun video(title: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$title"}]}}}"""
    private fun reel(title: String) =
        """{"reelItemRenderer":{"headline":{"simpleText":"$title"},"videoId":"abcdefghijk"}}"""
    private fun len(j: String) = JSONObject(j).getJSONArray("contents").length()

    @Test fun homeShortsShelfSectionRemovedWhole() {
        val sec = """{"richSectionRenderer":{"content":{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel("a")},${reel("b")}]}}}}"""
        val out = run(Config(hideShorts = true), """{"contents":[$sec,${video("ok")}]}""")
        assertEquals("empty richSectionRenderer must not remain", 1, len(out))
        assertFalse(out.contains("richSectionRenderer"))
    }

    @Test fun nonShortsRichShelfIsKept() {
        val shelf = """{"richShelfRenderer":{"title":{"runs":[{"text":"Latest posts"}]},"contents":[${video("post video")}]}}"""
        val out = run(Config(hideShorts = true), """{"contents":[$shelf,${video("ok")}]}""")
        assertEquals(2, len(out))
    }

    @Test fun shortsRichShelfWithIconRemoved() {
        val shelf = """{"richShelfRenderer":{"icon":{"iconType":"YOUTUBE_SHORTS_BRAND_24"},"title":{"runs":[{"text":"Shorts"}]},"contents":[]}}"""
        assertEquals(1, len(run(Config(hideShorts = true), """{"contents":[$shelf,${video("ok")}]}""")))
    }

    @Test fun gridShelfWithShortsLockupRemoved() {
        val shelf = """{"gridShelfViewModel":{"contents":[{"shortsLockupViewModel":{"overlayMetadata":{"primaryText":{"content":"x"}}}}]}}"""
        assertEquals(1, len(run(Config(hideShorts = true), """{"contents":[$shelf,${video("ok")}]}""")))
    }

    @Test fun shelfKeptWhenShortsShownOnlyBlockedItemRemoved() {
        val sec = """{"richSectionRenderer":{"content":{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel("Game night")},${reel("Cooking")}]}}}}"""
        val out = run(Config(hideShorts = false, keywords = listOf("game")), """{"contents":[$sec,${video("ok")}]}""")
        assertEquals(2, len(out))
        assertFalse(out.contains("Game night"))
        assertTrue(out.contains("Cooking"))
    }

    @Test fun keywordMatchingShelfTitleDoesNotDropShelf() {
        val sec = """{"richSectionRenderer":{"content":{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel("Cooking")}]}}}}"""
        val out = run(Config(hideShorts = false, keywords = listOf("short")), """{"contents":[$sec,${video("ok")}]}""")
        assertTrue("shelf with allowed items must stay", out.contains("Cooking"))
    }
}
