package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Unusual response shapes: a blocked item must go and its neighbours must stay, wherever the item list sits. */
class JsonShapesTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(kw: List<String> = listOf("badword"), shorts: Boolean = false, mixes: Boolean = false, pl: Boolean = false,
                    hideCh: List<String> = emptyList(), showKw: List<String> = emptyList()) =
        Config(keywords = kw, hideShorts = shorts, hideMixes = mixes, hidePlaylist = pl, hideChannels = hideCh, showKeywords = showKw)
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun t(s: String) = """{"runs":[{"text":"$s"}]}"""
    private fun video(title: String) = """{"videoRenderer":{"videoId":"v","title":${t(title)}}}"""
    private fun count(json: String, word: String) = Regex(word).findAll(json).count()

    private fun check(name: String, c: Config, json: String, bad: String = "badword", good: String = "goodtitle") {
        val out = run(c, json)
        assertFalse("$name: blocked item must be gone", out.contains(bad))
        assertTrue("$name: neighbour must stay", out.contains(good))
        JSONObject(out)   // still valid JSON
    }

    @Test fun searchSection() = check("search", cfg(),
        """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[${video("badword clip")},${video("goodtitle clip")}]}}]}}}}}""")

    @Test fun reloadContinuationItems() = check("reload", cfg(),
        """{"onResponseReceivedActions":[{"reloadContinuationItemsCommand":{"slot":"RELOAD_CONTINUATION_SLOT_BODY","continuationItems":[
            {"richItemRenderer":{"content":${video("badword clip").let { it.substring(1, it.length - 1) }.let { "{$it}" }}}},
            {"richItemRenderer":{"content":{"videoRenderer":{"title":${t("goodtitle clip")}}}}}]}}]}""")

    @Test fun appendContinuationVideoWithContext() = check("append", cfg(),
        """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[{"itemSectionRenderer":{"contents":[
            {"videoWithContextRenderer":{"headline":${t("badword clip")}}},{"videoWithContextRenderer":{"headline":${t("goodtitle clip")}}}]}}]}}]}""")

    @Test fun richGridLockup() = check("richGrid lockup", cfg(),
        """{"contents":{"richGridRenderer":{"contents":[
            {"richItemRenderer":{"content":{"lockupViewModel":{"metadata":{"lockupMetadataViewModel":{"title":{"content":"badword clip"}}}}}}},
            {"richItemRenderer":{"content":{"lockupViewModel":{"metadata":{"lockupMetadataViewModel":{"title":{"content":"goodtitle clip"}}}}}}}]}}}""")

    @Test fun shelfVerticalList() = check("shelf", cfg(),
        """{"contents":[{"shelfRenderer":{"content":{"verticalListRenderer":{"items":[${video("badword clip")},${video("goodtitle clip")}]}}}}]}""")

    @Test fun gridVideo() = check("grid", cfg(),
        """{"contents":[{"gridRenderer":{"items":[{"gridVideoRenderer":{"title":${t("badword clip")}}},{"gridVideoRenderer":{"title":${t("goodtitle clip")}}}]}}]}""")

    @Test fun channelRendererDesktop() = check("channelRenderer", cfg(kw = emptyList(), hideCh = listOf("badword")),
        """{"contents":[{"channelRenderer":{"title":{"simpleText":"badword"}}},{"channelRenderer":{"title":{"simpleText":"goodtitle"}}}]}""")

    @Test fun playlistInRichItem() = check("richItem playlist", cfg(kw = emptyList(), pl = true),
        """{"contents":[{"richItemRenderer":{"content":{"playlistRenderer":{"title":{"simpleText":"badword"}}}}},${video("goodtitle clip")}]}""")

    /* db422038: hide keywords judge playlist/radio cards when their own switch is off (direct and inside richItemRenderer). By reading: RED before, GREEN after. NOT RUN. */
    @Test fun playlistKindsKeywordWithSwitchOff() {
        for (k in listOf("playlistRenderer", "compactPlaylistRenderer", "radioRenderer")) {
            check("$k keyword", cfg(),
                """{"contents":[{"$k":{"title":{"simpleText":"badword"}}},${video("goodtitle clip")}]}""")
            check("$k in richItem keyword", cfg(),
                """{"contents":[{"richItemRenderer":{"content":{"$k":{"title":{"simpleText":"badword"}}}}},${video("goodtitle clip")}]}""")
        }
    }

    @Test fun playlistAsLockup() = check("lockup playlist", cfg(kw = emptyList(), pl = true),
        """{"contents":[{"lockupViewModel":{"contentType":"LOCKUP_CONTENT_TYPE_PLAYLIST","metadata":{"lockupMetadataViewModel":{"title":{"content":"badword"}}}}},${video("goodtitle clip")}]}""")

    @Test fun mixAsLockup() = check("lockup mix", cfg(kw = emptyList(), mixes = true),
        """{"contents":[{"lockupViewModel":{"contentType":"LOCKUP_CONTENT_TYPE_PLAYLIST","contentId":"RDbadword","metadata":{"lockupMetadataViewModel":{"title":{"content":"badword Mix"}}}}},${video("goodtitle clip")}]}""")

    @Test fun shortsInReload() = check("shorts reload", cfg(kw = emptyList(), shorts = true),
        """{"onResponseReceivedActions":[{"reloadContinuationItemsCommand":{"continuationItems":[{"richItemRenderer":{"content":{"reelItemRenderer":{"headline":${t("badword")}}}}},${video("goodtitle clip")}]}}]}""")

    @Test fun showOnlyDropsOthers() {
        val out = run(cfg(kw = emptyList(), showKw = listOf("kotlin")),
            """{"contents":[${video("kotlin intro")},${video("cooking show")},{"channelRenderer":{"title":{"simpleText":"cooking channel"}}}]}""")
        assertTrue(out.contains("kotlin intro")); assertFalse("show-only keeps only matches", out.contains("cooking show"))
        assertFalse("channel card is judged by Show-only too", out.contains("cooking channel"))
    }

    @Test fun deepNestingStillFilters() {
        var inner = """{"contents":[${video("badword clip")},${video("goodtitle clip")}]}"""
        repeat(120) { inner = """{"w":$inner}""" }
        val out = run(cfg(), inner)
        assertFalse("deeply nested response must still be filtered", out.contains("badword"))
    }
}
