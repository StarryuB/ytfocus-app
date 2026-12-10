package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Signed-in lane: Library / Subscriptions payloads must not lose the user's own content. */
class SignedInJsonTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun vid(t: String) = """{"videoWithContextRenderer":{"title":{"runs":[{"text":"$t"}]},"shortBylineText":{"runs":[{"text":"Chan"}]}}}"""
    private fun short() = """{"shortsLockupViewModel":{"overlayMetadata":{"primaryText":{"content":"a short"}}}}"""
    private fun playlist(t: String) = """{"compactPlaylistRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""
    private fun run(cfg: Config, json: String, exempt: Boolean = false): String {
        FilterConfig.update(cfg)
        return JsonFilter.process(json, exempt)
    }

    /* 1: Library playlists must survive the default config (hidePlaylist defaults true) */
    @Test fun libraryKeepsOwnPlaylists() {
        val j = """{"contents":[${playlist("My mix tape")},${playlist("Study")},${vid("Lecture")}]}"""
        val out = JSONObject(run(Config(), j, exempt = true)).getJSONArray("contents")
        assertEquals(3, out.length())
    }
    /* a hide keyword is the main layer: it also judges a Library playlist (same as it already judges a Library video); exempt only lifts hidePlaylist and Show-only. By reading: RED before db422038 (3 stay), GREEN after. NOT RUN. */
    @Test fun libraryPlaylistWithHideKeywordIsStillHidden() {
        val j = """{"contents":[${playlist("badword mix tape")},${playlist("Study")},${vid("Lecture")}]}"""
        val out = JSONObject(run(Config(keywords = listOf("badword")), j, exempt = true)).getJSONArray("contents")
        assertEquals(2, out.length())
        assertFalse(out.toString().contains("badword"))
    }
    @Test fun nonLibraryStillHidesPlaylists() {
        val j = """{"contents":[${playlist("Some playlist")},${vid("Lecture")}]}"""
        assertEquals(1, JSONObject(run(Config(), j)).getJSONArray("contents").length())
    }
    @Test fun libraryPathAndBodyDetection() {
        for (p in listOf("/feed/library", "/feed/history", "/feed/playlists", "/playlist?list=WL", "/playlist")) assertTrue(p, JsonFilter.isLibraryPath(p))
        for (p in listOf("/", "/feed/subscriptions", "/watch?v=abc", "/results?search_query=playlist")) assertFalse(p, JsonFilter.isLibraryPath(p))
        assertTrue(JsonFilter.isLibraryBody("""{"browseId":"FElibrary"}"""))
        assertTrue(JsonFilter.isLibraryBody("""{"context":{},"browseId":"FEhistory"}"""))
        assertTrue(JsonFilter.isLibraryBody("""{"browseId":"VLPLabc123"}"""))
        assertFalse(JsonFilter.isLibraryBody("""{"browseId":"FEwhat_to_watch"}"""))
        assertFalse(JsonFilter.isLibraryBody("""{"browseId":"FEsubscriptions"}"""))
    }

    /* 2: by design (EndpointPropTest) a shelf holding a Short leaf is removed whole; a Shorts-only shelf goes, normal sections stay */
    @Test fun shortsOnlyShelfStillRemoved() {
        val shelf = """{"richSectionRenderer":{"content":{"richShelfRenderer":{"contents":[{"richItemRenderer":{"content":${short()}}}]}}}}"""
        val out = JSONObject(run(Config(hideShorts = true), """{"contents":[$shelf,${vid("Keep")}]}"""))
        assertEquals(1, out.getJSONArray("contents").length())
    }

    /* Referer must not decide when the browse request names its page (SPA: Referer is still the previous page) */
    @Test fun channelContextFromBrowseIdNotReferer() {
        // Home feed requested while the document still sits on a channel page
        assertFalse(JsonFilter.isChannelContext("/youtubei/v1/browse", "/@SomeChannel", """{"browseId":"FEwhat_to_watch"}"""))
        // channel opened from Home: Referer is Home, body names the channel
        assertTrue(JsonFilter.isChannelContext("/youtubei/v1/browse", "/", """{"browseId":"UCabcdefghijklmnopqrstuv","params":"x"}"""))
        // continuation (scroll) has no browseId: Referer is the only signal
        assertTrue(JsonFilter.isChannelContext("/youtubei/v1/browse", "/@SomeChannel", """{"continuation":"4qmFs"}"""))
        assertFalse(JsonFilter.isChannelContext("/youtubei/v1/browse", "/", """{"continuation":"4qmFs"}"""))
        // HTML page load of a channel
        assertTrue(JsonFilter.isChannelContext("/@SomeChannel", "", ""))
        assertEquals("FEhistory", JsonFilter.browseIdOf("""{"a":1,"browseId":"FEhistory"}"""))
        assertNull(JsonFilter.browseIdOf("""{"continuation":"x"}"""))
    }

    /* 4: Show-only is exempt on library pages (exempt flag) and still active elsewhere */
    @Test fun showOnlyExemptInLibrary() {
        val cfg = Config(hidePlaylist = false, showKeywords = listOf("piano"))
        val j = """{"contents":[${vid("Piano lesson")},${vid("Cooking")},${playlist("Watch later stuff")}]}"""
        assertEquals(3, JSONObject(run(cfg, j, exempt = true)).getJSONArray("contents").length())
        val non = run(cfg, j)
        assertFalse(non.contains("Cooking"))   // Show-only still active outside Library
        assertTrue(non.contains("Piano lesson"))
    }
}
