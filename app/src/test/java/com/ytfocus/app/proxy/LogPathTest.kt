package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* lane/channel-handle-in-path-log. A debug log line shows the endpoint (what kind of request was skipped or timed), not which channel, video or playlist the user opened. */
class LogPathTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun queryAndFragmentAreCut() {
        assertEquals("/results", Http1.logPath("/results?search_query=secret+words"))
        assertEquals("/watch", Http1.logPath("/watch?v=abc123&list=PL1#t=5"))
    }
    @Test fun handleAndIdsBecomeAStar() {
        assertEquals("/@*", Http1.logPath("/@somechannel"))
        assertEquals("/@*/videos", Http1.logPath("/@somechannel/videos?view=0"))
        assertEquals("/channel/*/videos", Http1.logPath("/channel/UCabcdefghijklmnopqrstuv/videos"))
        assertEquals("/c/*", Http1.logPath("/c/SomeName"))
        assertEquals("/user/*", Http1.logPath("/user/someone"))
        assertEquals("/shorts/*", Http1.logPath("/shorts/AbCdEfGhIjK"))
        assertEquals("/live/*", Http1.logPath("/live/AbCdEfGhIjK?feature=share"))
        assertEquals("/embed/*", Http1.logPath("/embed/AbCdEfGhIjK"))
        assertEquals("/playlist", Http1.logPath("/playlist?list=PL123"))
    }
    @Test fun theEndpointKindSurvivesSoBigSkipAndBrSkipStayDiagnosable() {
        for (p in listOf("/youtubei/v1/browse", "/youtubei/v1/next", "/youtubei/v1/search", "/watch", "/results", "/feed/subscriptions", "/", "", "/s/player/abc/base.js"))
            assertEquals(p, Http1.logPath("$p?x=1"))
    }
    @Test fun anyOtherNameIsNotInTheOutput() {
        val out = Http1.logPath("/@Alice/community?q=zed")
        assertFalse(out, out.contains("Alice") || out.contains("zed"))
        assertTrue(out, out.startsWith("/@*"))
    }
}
