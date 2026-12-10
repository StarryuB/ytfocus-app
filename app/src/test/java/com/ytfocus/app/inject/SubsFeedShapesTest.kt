package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/subs-feed-shapes. A shelf whose items the filter removes one by one (keyword or channel hit on every Short/video of it) was left as an
 * empty shell: isEmptiedSection only knew itemSectionRenderer and shelfRenderer.content.*ListRenderer, not the Home/Subscriptions/search shelves
 * richSectionRenderer>richShelfRenderer(contents), richSectionRenderer>reelShelfRenderer(items) and gridShelfViewModel(contents; real shape from
 * tests/dom-regression/fixtures/m-search.html.gz: itemSectionRenderer.contents[n].gridShelfViewModel {contents:[shortsLockupViewModel...], header}).
 * RED by reading: the shell stays with its title and no cards. NOT RUN (no gradle).
 */
class SubsFeedShapesTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun run(cfg: Config, json: String): String { FilterConfig.update(cfg); return JsonFilter.process(json) }
    private fun video(title: String) = """{"videoWithContextRenderer":{"title":{"runs":[{"text":"$title"}]},"shortBylineText":{"runs":[{"text":"Chan"}]}}}"""
    private fun reel(title: String) = """{"reelItemRenderer":{"headline":{"simpleText":"$title"},"videoId":"abcdefghijk"}}"""
    private fun lockup(title: String) = """{"shortsLockupViewModel":{"overlayMetadata":{"primaryText":{"content":"$title"}}}}"""
    private fun len(j: String) = JSONObject(j).getJSONArray("contents").length()
    private val game = Config(hideShorts = false, keywords = listOf("game"))

    @Test fun reelShelfEmptiedByKeywordsLeavesNoSection() {
        val sec = """{"richSectionRenderer":{"content":{"reelShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"items":[${reel("Game night")},${reel("Game two")}]}}}}"""
        val out = run(game, """{"contents":[$sec,${video("ok")}]}""")
        assertEquals(out, 1, len(out)); assertFalse(out.contains("richSectionRenderer"))
    }
    @Test fun richShelfEmptiedByKeywordsLeavesNoSection() {
        val sec = """{"richSectionRenderer":{"content":{"richShelfRenderer":{"title":{"runs":[{"text":"Latest"}]},"contents":[{"richItemRenderer":{"content":${video("Game news")}}}]}}}}"""
        val out = run(game, """{"contents":[$sec,${video("ok")}]}""")
        assertEquals(out, 1, len(out)); assertFalse(out.contains("richShelfRenderer"))
    }
    @Test fun bareRichShelfEmptiedByKeywordsIsDropped() {
        val shelf = """{"richShelfRenderer":{"title":{"runs":[{"text":"Latest"}]},"contents":[{"richItemRenderer":{"content":${video("Game news")}}}]}}"""
        assertEquals(1, len(run(game, """{"contents":[$shelf,${video("ok")}]}""")))
    }
    @Test fun gridShelfViewModelEmptiedByKeywordsIsDropped() {
        val shelf = """{"gridShelfViewModel":{"contents":[${lockup("Game one")},${lockup("Game two")}],"header":{"sectionHeaderViewModel":{"headline":{"content":"Latest from X"}}}}}"""
        val out = run(game, """{"contents":[$shelf,${video("ok")}]}""")
        assertEquals(out, 1, len(out)); assertFalse(out.contains("gridShelfViewModel"))
    }
    @Test fun aShelfThatKeepsACardStays() {
        val shelf = """{"gridShelfViewModel":{"contents":[${lockup("Game one")},${lockup("Cooking")}]}}"""
        val out = run(game, """{"contents":[$shelf,${video("ok")}]}""")
        assertEquals(2, len(out)); assertTrue(out.contains("Cooking")); assertFalse(out.contains("Game one"))
    }
    @Test fun anAlreadyEmptyShelfIsNotTouchedByAnUnrelatedRemoval() {
        /* the shell rule only fires for a shelf the filter itself just emptied */
        val shelf = """{"richShelfRenderer":{"title":{"runs":[{"text":"Latest"}]},"contents":[]}}"""
        assertEquals(2, len(run(game, """{"contents":[$shelf,${video("ok")}]}""")))
    }
}
