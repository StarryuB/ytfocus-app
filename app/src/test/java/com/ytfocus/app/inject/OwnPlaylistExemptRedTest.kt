package com.ytfocus.app.inject

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * lane/red-topics, base 70e8586. RED first: Show-only topics must not hide videos the user opened from their own lists.
 * Rule (main, 22:49): a watch page opened from Library / History / a playlist (list=PL..., LL, WL) is exempt from Show-only;
 * a Mix (list=RD...) is NOT exempt; Hide keywords and Hide channels always win, exempt or not.
 *
 * The exemption is wired in Http1 (exemptShow = showOnChannels... || isLibraryPath(reqPath) || isLibraryBody(body)).
 * These tests pin the two predicates the GREEN change is expected to extend, and the Blocker behaviour that must not change.
 * Expected RED at 70e8586 (assertion failure, not a compile error): watchOpenedFromOwnPlaylistIsExempt, watchOpenedFromLikedOrWatchLaterIsExempt, nextRequestForOwnPlaylistIsExempt.
 */
class OwnPlaylistExemptRedTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Before fun setUp() {
        FilterConfig.update(Config(
            hideShorts = false, hideMixes = false, hidePlaylist = false,
            showKeywords = listOf("kotlin"), keywords = listOf("spoiler")
        ))
    }
    @After fun tearDown() { FilterConfig.update(Config()) }

    // ---- path of the watch page itself ----
    @Test fun watchOpenedFromOwnPlaylistIsExempt() {
        assertTrue(JsonFilter.isLibraryPath("/watch?v=abc123&list=PLabcdefghijk"))
        assertTrue(JsonFilter.isLibraryPath("/watch?v=abc123&list=PLabcdefghijk&index=4"))
        assertTrue(JsonFilter.isLibraryPath("/watch?list=PLabcdefghijk&v=abc123"))
    }
    @Test fun watchOpenedFromLikedOrWatchLaterIsExempt() {
        assertTrue(JsonFilter.isLibraryPath("/watch?v=abc123&list=LL"))
        assertTrue(JsonFilter.isLibraryPath("/watch?v=abc123&list=WL&index=2"))
    }

    // ---- body of the /youtubei/v1/next request that the watch page makes ----
    @Test fun nextRequestForOwnPlaylistIsExempt() {
        assertTrue(JsonFilter.isLibraryBody("""{"videoId":"abc123","playlistId":"PLabcdefghijk"}"""))
        assertTrue(JsonFilter.isLibraryBody("""{"videoId":"abc123","playlistId":"LL"}"""))
        assertTrue(JsonFilter.isLibraryBody("""{"videoId":"abc123","playlistId":"WL"}"""))
    }
    @Test fun mixAndPlainWatchAreNotExempt() {
        assertFalse(JsonFilter.isLibraryPath("/watch?v=abc123&list=RDabc123"))
        assertFalse(JsonFilter.isLibraryPath("/watch?v=abc123"))
        assertFalse(JsonFilter.isLibraryPath("/results?search_query=x&list=PLabc"))   /* only /watch counts */
        assertFalse(JsonFilter.isLibraryBody("""{"videoId":"abc123","playlistId":"RDabc123"}"""))
        assertFalse(JsonFilter.isLibraryBody("""{"videoId":"abc123"}"""))
        // NOTE for GREEN: this test passes at 70e8586 because nothing matches yet. It must stay green after the change.
    }

    // ---- Blocker behaviour that must not change (guards) ----
    private fun listWith(title: String) =
        """{"contents":{"items":[{"videoRenderer":{"videoId":"v1","title":{"runs":[{"text":"$title"}]}}}]}}"""

    @Test fun showOnlyHidesNonMatchingWhenNotExempt() {
        val out = JsonFilter.process(listWith("Cooking pasta"), exemptShow = false)
        assertFalse(out.contains("Cooking pasta"))
    }
    @Test fun exemptKeepsNonMatchingVideo() {
        val out = JsonFilter.process(listWith("Cooking pasta"), exemptShow = true)
        assertTrue(out.contains("Cooking pasta"))
    }
    @Test fun hideAlwaysWinsEvenWhenExempt() {
        val out = JsonFilter.process(listWith("Kotlin spoiler"), exemptShow = true)
        assertFalse(out.contains("Kotlin spoiler"))
        assertTrue(JsonFilter.Blocker(FilterConfig.current, exemptShow = true).blocks(JsonFilter.norm("Kotlin spoiler"), ""))
    }
}
