package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Pins a rule on purpose (README, "Where Show-only topics do not apply"): every VL... browse id is Library, whatever page the user came from. A playlist opened
   from a channel is still the user's playlist. Change this only together with the README and Http1 exemptShow. */
class LibraryRulePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val browse = "/youtubei/v1/browse"
    @Test fun everyVlPlaylistIsLibraryEvenFromAChannelPage() {
        for (id in listOf("VLWL", "VLLL", "VLPLabc123", "VLUUabcdefghijklmnopqrstuv", "VLOLAK5uy_x")) {
            val body = """{"browseId":"$id"}"""
            assertTrue(id, JsonFilter.isLibraryBody(body))
            assertTrue(id, JsonFilter.isLibraryContext(browse, "/@SomeChannel", body))
            assertTrue(id, JsonFilter.isLibraryContext(browse, "/", body))
            assertFalse("a playlist id is not a channel: $id", JsonFilter.isChannelContext(browse, "/@SomeChannel", body))
        }
    }
    @Test fun channelAndHomeIdsAreNotLibrary() {
        for (id in listOf("UCabcdefghijklmnopqrstuv", "FEwhat_to_watch", "FEsubscriptions", "FEexplore")) {
            assertFalse(id, JsonFilter.isLibraryContext(browse, "/feed/history", """{"browseId":"$id"}"""))
        }
    }
}
