package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Channel home featured video / trailer: channelVideoPlayerRenderer is an element of itemSectionRenderer.contents. */
class ChannelFeaturedTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun doc(featured: String) =
        """{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"channelVideoPlayerRenderer":{"videoId":"v","title":{"runs":[{"text":"$featured"}]}}}]}},{"shelfRenderer":{"title":{"runs":[{"text":"Uploads"}]}}}]}}}"""

    @Test fun hideKeywordRemovesFeatured() {
        val out = run(Config(keywords = listOf("badword")), doc("badword trailer"))
        assertFalse(out.contains("badword")); assertTrue("neighbour shelf stays", out.contains("Uploads")); JSONObject(out)
    }
    @Test fun neutralFeaturedStays() {
        val j = doc("goodtitle trailer")
        assertEquals(j, run(Config(keywords = listOf("badword")), j))
    }
    @Test fun showOnlyDropsNonMatchingFeatured() {
        val out = run(Config(keywords = emptyList(), showKeywords = listOf("kotlin"), showOnChannels = true), doc("cooking trailer"))
        assertFalse(out.contains("cooking trailer"))
    }
    @Test fun showOnlyKeepsMatchingFeatured() {
        val out = run(Config(keywords = emptyList(), showKeywords = listOf("kotlin"), showOnChannels = true), doc("kotlin trailer"))
        assertTrue(out.contains("kotlin trailer"))
    }
    @Test fun realChannelHome() {
        val f = File(System.getenv("YTF_REAL2_DIR") ?: "/data/ytfocus/real2", "ch_MKBHD.json"); com.ytfocus.app.RealData.require(f.isFile)
        val txt = f.readText()
        assertTrue(txt.contains("channelVideoPlayerRenderer"))
        val out = run(Config(keywords = listOf("=motorola"), hideShorts = false, hidePlaylist = false, hideMixes = false), txt)
        assertFalse("featured 'Is Motorola... Back?' must be gone", out.contains("Is Motorola... Back?"))
        JSONObject(out)
    }
}
