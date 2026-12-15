package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/kw6. REAL capture: the ytInitialData of m.youtube.com/results?search_query=歌曲 (guest, 2026-12-14), trimmed to the renderers
 * the filter reads (thumbnails, menus, navigation endpoints, tracking removed; headlines, bylines and counts kept) and stored as
 * app/src/test/resources/real-search-zh.json. 20 videoWithContextRenderer cards - the renderer the mobile search page uses, whose
 * title sits in `headline` and channel in `shortBylineText`.
 * Numbers from the compiled JsonFilter on this capture (UTF-8 keyword file, not a JVM argument: a CJK argument is destroyed by the
 * platform charset before it is matched): "音乐" removes 12 of the 20, "抖音" 9, the channel name "音乐盒" 11, "cooking" 0.
 * "=音乐" removed 0 before the CJK exact-word fix and 12 after it, the same 12 the DOM layer hides.
 */
class JsonSearchVideoWithContextTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private val doc: String = javaClass.getResourceAsStream("/real-search-zh.json")!!.readBytes().toString(Charsets.UTF_8)
    /* objects only: the capture also holds one string VALUE equal to the key name, which an occurrence count would take for a card */
    private fun count(json: String) = Regex("\"videoWithContextRenderer\"\\s*:\\s*\\{").findAll(json).count()
    private fun cfg(vararg kw: String) =
        FilterConfig.update(Config(keywords = kw.toList(), hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))

    @Test fun theCaptureHasTwentyMobileSearchCards() {
        assertEquals(20, count(doc))
        val first = JSONObject(doc).getJSONObject("contents").getJSONObject("sectionListRenderer")
            .getJSONArray("contents").getJSONObject(0).getJSONObject("itemSectionRenderer")
            .getJSONArray("contents").getJSONObject(0).getJSONObject("videoWithContextRenderer")
        assertTrue(first.getJSONObject("headline").getJSONArray("runs").getJSONObject(0).getString("text").isNotEmpty())
        assertEquals("音乐盒", first.getJSONObject("shortBylineText").getJSONArray("runs").getJSONObject(0).getString("text"))
    }

    @Test fun aChineseKeywordRemovesItsCards() {
        cfg("音乐")
        assertEquals(8, count(JsonFilter.process(doc)))   /* 12 of 20 removed */
    }

    @Test fun theExactWordOperatorDoesNotReachInsideAChineseRun() {
        /* The "=word" shortcut for scripts written without spaces was reverted on 2026-12-14: a run of Han/kana is one word,
           so "=音乐" matches "音乐盒" only when the run ends there, and it does not here. The channel-name rule still removes
           the cards of 音乐盒 itself (aChineseKeywordRemovesItsCards / theChannelNameIsJudgedToo cover that). */
        cfg("=音乐")
        assertEquals(20, count(JsonFilter.process(doc)))   /* nothing removed: 音乐 is not a word of 音乐盒 */
    }

    @Test fun theChannelNameIsJudgedToo() {
        cfg("音乐盒")
        assertEquals(9, count(JsonFilter.process(doc)))   /* 11 removed */
    }

    @Test fun anUnrelatedKeywordRemovesNothing() {
        cfg("cooking")
        assertEquals(20, count(JsonFilter.process(doc)))
    }
}
