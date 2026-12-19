package com.ytfocus.app.proxy

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * (1) lane/red-5, base a042f15. Http1 decides exemptShow from: the channel rule (request path, browse id, or Referer) OR isLibraryPath(request path)
 * OR isLibraryBody(request body). A scroll continuation on History / Library / a playlist is a POST /youtubei/v1/browse with only a
 * continuation token: its path is /youtubei/..., its body has no browseId, and only its Referer names the page. The channel rule reads the Referer;
 * the library rule does not (read at a042f15, Http1.kt around the exemptShow expression). Prediction: the three "referer" tests are RED.
 * SYNTHETIC data: the JSON shape is a minimal continuation answer, not a capture. Not compiled or run by the author.
 */
class LibraryContinuationRefererRedTest {
    @get:Rule val isolated = IsolatedFilterState()
    @get:Rule val proxyState = ProxyStateRule()

    private fun video(t: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"$t"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}"""
    private val json = """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${video("Kotlin tutorial")},${video("Cooking pho")}]}}]}"""

    /** Sends one continuation POST with the given Referer and returns the JSON the browser receives. */
    private fun answer(referer: String?, body: String = """{"continuation":"TOKEN123"}""", cfg: Config = Config(showKeywords = listOf("kotlin"))): String {
        FilterConfig.update(cfg)
        FakeTlsOrigin { s, _, _ -> FakeTlsOrigin.respond(s, "application/json; charset=UTF-8", json.toByteArray()) }.use { o ->
            val req = "POST /youtubei/v1/browse?prettyPrint=false HTTP/1.1\r\nHost: www.youtube.com\r\nContent-Type: application/json\r\n" +
                (if (referer != null) "Referer: $referer\r\n" else "") + "Content-Length: ${body.length}\r\n\r\n$body"
            return String(clientBody(o.relay(req)), Charsets.UTF_8)
        }
    }

    // ---- RED: Referer names the user's own content ----
    @Test fun historyContinuationKeepsNonMatchingVideos() {
        val out = answer("https://m.youtube.com/feed/history")
        assertTrue("Show-only must not hide the user's History on scroll: $out", out.contains("Cooking pho"))
    }
    @Test fun libraryAndPlaylistContinuationsKeepNonMatchingVideos() {
        for (ref in listOf("https://m.youtube.com/feed/library", "https://m.youtube.com/feed/playlists", "https://m.youtube.com/playlist?list=PLabcdefghijk")) {
            assertTrue("referer $ref", answer(ref).contains("Cooking pho"))
        }
    }
    @Test fun watchFromOwnPlaylistContinuationKeepsNonMatchingVideos() {
        // same rule as OwnPlaylistExemptRedTest (lane/red-topics): PL*, LL, WL exempt
        for (ref in listOf("https://m.youtube.com/watch?v=abc&list=PLabcdefghijk", "https://m.youtube.com/watch?v=abc&list=LL", "https://m.youtube.com/watch?v=abc&list=WL")) {
            assertTrue("referer $ref", answer(ref).contains("Cooking pho"))
        }
    }

    // ---- guards (expected to pass at a042f15, must stay green) ----
    @Test fun searchRefererStillAppliesShowOnly() {
        assertFalse(answer("https://m.youtube.com/results?search_query=x").contains("Cooking pho"))
    }
    @Test fun noRefererStillAppliesShowOnly() {
        assertFalse(answer(null).contains("Cooking pho"))
    }
    @Test fun mixRefererIsNotExempt() {
        assertFalse(answer("https://m.youtube.com/watch?v=abc&list=RDabc").contains("Cooking pho"))
    }
    @Test fun channelRefererIsExemptWhileShowOnChannelsIsOff() {
        // the default is showOnChannels = true since 1.3, so this test sets the flag it is about instead of
        // leaning on the default: the exemption it guards only exists while the switch is off.
        assertTrue(answer("https://m.youtube.com/@GoogleDevelopers/videos",
            cfg = Config(showKeywords = listOf("kotlin"), showOnChannels = false)).contains("Cooking pho"))
    }
    @Test fun historyBrowseIdBodyIsExemptWithoutReferer() {
        assertTrue(answer(null, """{"browseId":"FEhistory"}""").contains("Cooking pho"))
    }
    @Test fun hideKeywordWinsEvenOnHistory() {
        val out = answer("https://m.youtube.com/feed/history", cfg = Config(keywords = listOf("cooking"), showKeywords = listOf("kotlin")))
        assertFalse(out.contains("Cooking pho")); assertTrue(out.contains("Kotlin tutorial"))
    }
}
