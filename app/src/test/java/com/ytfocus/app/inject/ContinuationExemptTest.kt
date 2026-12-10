package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Static review of the continuation / Referer exemption (Http1 exemptShow). Bodies are shaped like the ones in SignedInJsonTest (no real Library
   fixture exists in the repo); the Referer rule is the documented one: the document URL is still the previous page during a navigation. */
class ContinuationExemptTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val browse = "/youtubei/v1/browse"
    private val cont = """{"context":{},"continuation":"4qmFsgK"}"""

    @Test fun scrollOfLibraryAndHistoryIsExempt() {
        assertTrue(JsonFilter.isLibraryContext(browse, "/feed/history", cont))
        assertTrue(JsonFilter.isLibraryContext(browse, "/feed/library", cont))
        assertTrue(JsonFilter.isLibraryContext(browse, "/playlist", cont))
        assertTrue(JsonFilter.isLibraryContext(browse + "?prettyPrint=false", "/feed/history", cont))
    }
    @Test fun scrollOfOtherPagesIsNotExempt() {
        assertFalse(JsonFilter.isLibraryContext(browse, "/", cont))
        assertFalse(JsonFilter.isLibraryContext(browse, "/feed/subscriptions", cont))
        assertFalse(JsonFilter.isLibraryContext(browse, "", cont))
    }
    @Test fun browseWithAnIdWinsOverTheStaleReferer() {
        assertFalse(JsonFilter.isLibraryContext(browse, "/feed/history", """{"browseId":"FEwhat_to_watch"}"""))
        assertTrue(JsonFilter.isLibraryContext(browse, "/", """{"browseId":"FEhistory"}"""))
    }
    @Test fun searchNextAndGuideFromALibraryPageAreNotExempt() {
        for (path in listOf("/youtubei/v1/search", "/youtubei/v1/next", "/youtubei/v1/guide")) {
            assertFalse(path, JsonFilter.isLibraryContext(path, "/feed/history", """{"query":"x","continuation":"abc"}"""))
            assertFalse(path, JsonFilter.isLibraryContext(path, "/feed/library", """{"videoId":"abc"}"""))
        }
    }
    @Test fun searchAndNextFromAChannelPageAreNotChannelContext() {
        assertFalse(JsonFilter.isChannelContext("/youtubei/v1/search", "/@SomeChannel", """{"query":"cats"}"""))
        assertFalse(JsonFilter.isChannelContext("/youtubei/v1/next", "/@SomeChannel", """{"videoId":"abc"}"""))
        assertFalse(JsonFilter.isChannelContext("/youtubei/v1/search", "/@SomeChannel", cont))
    }
    @Test fun channelScrollStaysChannelContext() {
        assertTrue(JsonFilter.isChannelContext(browse, "/@SomeChannel", cont))
        assertTrue(JsonFilter.isChannelContext(browse, "/channel/UCabcdefghijklmnopqrstuv", cont))
        assertFalse(JsonFilter.isChannelContext(browse, "/", cont))
    }
    @Test fun continuationDetection() {
        assertTrue(JsonFilter.isBrowseContinuation(browse, cont))
        assertFalse(JsonFilter.isBrowseContinuation(browse, """{"browseId":"FEhistory","continuation":"x"}"""))
        assertFalse(JsonFilter.isBrowseContinuation("/youtubei/v1/next", cont))
        assertFalse(JsonFilter.isBrowseContinuation(browse, ""))
    }
}
