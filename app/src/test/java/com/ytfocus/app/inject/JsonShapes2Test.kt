package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** More real shapes: search suggestions, newer video-ish renderers, continuation responses, and big payloads. */
class JsonShapes2Test {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(kw: List<String> = listOf("badword"), showKw: List<String> = emptyList(), pl: Boolean = false, mixes: Boolean = false) =
        Config(keywords = kw, showKeywords = showKw, hidePlaylist = pl, hideMixes = mixes)
    private fun run(c: Config, json: String): String { FilterConfig.update(c); return JsonFilter.process(json) }
    private fun t(s: String) = """{"runs":[{"text":"$s"}]}"""
    private fun video(title: String) = """{"videoRenderer":{"videoId":"v","title":${t(title)}}}"""

    private fun check(name: String, c: Config, json: String, bad: String = "badword", good: String = "goodtitle") {
        val out = run(c, json)
        assertFalse("$name: blocked item must be gone", out.contains(bad))
        assertTrue("$name: neighbour must stay", out.contains(good))
        JSONObject(out)
    }

    private fun sugg(s: String) = """{"searchSuggestionRenderer":{"suggestion":${t(s)},"navigationEndpoint":{"searchEndpoint":{"query":"$s"}}}}"""
    private val suggJson = """{"contents":[{"searchSuggestionsSectionRenderer":{"contents":[${sugg("neutral one")},${sugg("neutral two")},${sugg("cooking pasta")}]}}]}"""

    @Test fun suggestionsUntouchedWithHideKeywords() {
        val out = run(cfg(kw = listOf("asmr", "prank")), suggJson)
        assertEquals(suggJson, out)
    }
    @Test fun suggestionsUntouchedWithShowOnly() {
        val out = run(cfg(kw = emptyList(), showKw = listOf("kotlin")), suggJson)
        assertTrue("Show-only must not empty the suggestion list", out.contains("neutral one") && out.contains("neutral two") && out.contains("cooking pasta"))
    }
    @Test fun suggestionsLegacyArrayUntouched() {
        val j = """{"searchSuggestions":[{"query":"neutral one"},{"query":"neutral two"}]}"""
        assertEquals(j, run(cfg(kw = emptyList(), showKw = listOf("kotlin")), j))
    }

    @Test fun videoCardRenderer() = check("videoCardRenderer", cfg(),
        """{"contents":[{"videoCardRenderer":{"title":${t("badword clip")}}},{"videoCardRenderer":{"title":${t("goodtitle clip")}}}]}""")
    @Test fun movieRenderer() = check("movieRenderer", cfg(),
        """{"contents":[{"movieRenderer":{"title":${t("badword movie")}}},{"movieRenderer":{"title":${t("goodtitle movie")}}}]}""")
    @Test fun compactRadioRenderer() = check("compactRadioRenderer", cfg(kw = emptyList(), mixes = true),
        """{"contents":[{"compactRadioRenderer":{"title":{"simpleText":"badword Mix"}}},${video("goodtitle clip")}]}""")
    @Test fun gridPlaylistRenderer() = check("gridPlaylistRenderer", cfg(kw = emptyList(), pl = true),
        """{"contents":[{"gridPlaylistRenderer":{"title":${t("badword list")}}},${video("goodtitle clip")}]}""")

    @Test fun searchContinuation() = check("search continuation", cfg(),
        """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[{"itemSectionRenderer":{"contents":[${video("badword clip")},${video("goodtitle clip")}]}},{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"tok"}}}}]}}]}""")
    @Test fun searchContinuationKeepsToken() {
        val out = run(cfg(), """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[{"itemSectionRenderer":{"contents":[${video("badword clip")}]}},{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"tok"}}}}]}}]}""")
        assertTrue("continuation token must survive when every video is removed", out.contains("\"tok\""))
    }
    @Test fun browseContinuationRichGrid() = check("browse continuation", cfg(),
        """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[{"richItemRenderer":{"content":${video("badword clip").removePrefix("{").removeSuffix("}").let { "{$it}" }}}},{"richItemRenderer":{"content":{"videoRenderer":{"title":${t("goodtitle clip")}}}}},{"continuationItemRenderer":{"x":1}}]}}]}""")
    @Test fun browseContinuationKeepsToken() {
        val out = run(cfg(), """{"onResponseReceivedActions":[{"reloadContinuationItemsCommand":{"continuationItems":[{"richItemRenderer":{"content":{"videoRenderer":{"title":${t("badword")}}}}},{"continuationItemRenderer":{"x":"keepme"}}]}}]}""")
        assertTrue(out.contains("keepme"))
    }

    private fun big(n: Int, badEvery: Int): Pair<String, Int> {
        val sb = StringBuilder("""{"contents":{"twoColumnSearchResultsRenderer":{"items":[""")
        var bad = 0
        for (i in 0 until n) {
            if (i > 0) sb.append(',')
            val b = i % badEvery == 0; if (b) bad++
            sb.append("""{"videoRenderer":{"videoId":"id$i","title":${t(if (b) "badword clip $i" else "goodtitle clip $i")},"descriptionSnippet":${t("x".repeat(300))},"thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/id$i/hq.jpg","width":480,"height":360}]}}}""")
        }
        return sb.append("]}}}").toString() to bad
    }

    @Test fun payload5MB() {
        val (json, bad) = big(12000, 4)
        assertTrue("payload must be 5MB+", json.length > 5_000_000)
        val rt = Runtime.getRuntime(); System.gc()
        val before = rt.totalMemory() - rt.freeMemory()
        FilterConfig.update(cfg())
        val t0 = System.nanoTime()
        val out = JsonFilter.process(json)
        val ms = (System.nanoTime() - t0) / 1_000_000
        val after = rt.totalMemory() - rt.freeMemory()
        println("PAYLOAD5MB bytes=${json.length} ms=$ms heapDeltaMB=${(after - before) / 1_048_576} removed=$bad")
        assertFalse(out.contains("badword"))
        assertEquals(12000 - bad, Regex("goodtitle").findAll(out).count())
        assertTrue("5MB filter took ${ms}ms", ms < com.ytfocus.app.Slow.ms(30_000))
    }
    @Test fun payload5MBNothingToRemoveReturnsSame() {
        val (json, _) = big(12000, Int.MAX_VALUE) // i=0 is bad; replace
        val clean = json.replace("badword", "fine")
        FilterConfig.update(cfg())
        val t0 = System.nanoTime(); val out = JsonFilter.process(clean); val ms = (System.nanoTime() - t0) / 1_000_000
        println("PAYLOAD5MB_CLEAN ms=$ms")
        assertSame(clean, out)
        assertTrue("took ${ms}ms", ms < com.ytfocus.app.Slow.ms(30_000))
    }
}
