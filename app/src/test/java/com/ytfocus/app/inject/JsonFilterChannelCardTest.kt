package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** /results channel cards (compactChannelRenderer, real shape from ytInitialData: title, subscriberCountText, channelId) are filtered
 *  in the data like video cards, so no card flashes before the DOM rule hides it (lane channel-json). */
class JsonFilterChannelCardTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(cfg: Config, json: String): String { FilterConfig.update(cfg); return JsonFilter.process(json) }
    private fun ch(name: String) = """{"compactChannelRenderer":{"channelId":"UCabc","title":{"simpleText":"$name"},"subscriberCountText":{"simpleText":"101.000 Abonnenten"}}}"""
    private fun video(t: String) = """{"videoWithContextRenderer":{"headline":{"runs":[{"text":"$t"}]}}}"""
    private fun n(j: String) = JSONObject(j).getJSONArray("contents").length()

    @Test fun hideKeywordInChannelNameRemovesCard() {
        val out = run(Config(keywords = listOf("kotlin")), """{"contents":[${ch("Kotlin by JetBrains")},${ch("Denis Kitchen")},${video("ok")}]}""")
        assertEquals(2, n(out)); assertFalse(out.contains("JetBrains"))
    }
    @Test fun hideChannelByNameRemovesCard() {
        val out = run(Config(hideChannels = listOf("Denis Kitchen")), """{"contents":[${ch("Denis Kitchen")},${ch("Other")}]}""")
        assertEquals(1, n(out)); assertTrue(out.contains("Other"))
    }
    @Test fun showOnlyKeepsMatchingChannelCardDropsOthers() {
        val out = run(Config(showKeywords = listOf("python")), """{"contents":[${ch("Python Programming Channel")},${ch("Denis Kitchen")}]}""")
        assertEquals(1, n(out)); assertTrue(out.contains("Python Programming"))
    }
    @Test fun noFiltersLeavesChannelCardsAlone() {
        val d = """{"contents":[${ch("Kotlin by JetBrains")}]}"""
        assertEquals(d, run(Config(), d))
    }
}
