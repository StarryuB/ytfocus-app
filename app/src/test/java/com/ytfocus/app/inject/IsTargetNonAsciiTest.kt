package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Written, NOT run (gradle paused). Pairs with tools/fuzz/watch-path-fuzz.py + WatchPathReplica.java. */
class IsTargetNonAsciiTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun kelvinSignIsNotAnAsciiK() = assertFalse(FilterConfig.isTarget("\u212Astudio.youtube.com"))
    @Test fun asciiStillMatches() { assertTrue(FilterConfig.isTarget("Studio.YouTube.com.")); assertTrue(FilterConfig.isTarget("m.youtube.com")); assertFalse(FilterConfig.isTarget("youtu.be")) }
}
