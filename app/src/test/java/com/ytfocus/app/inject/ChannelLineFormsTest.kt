package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lane/channel-filter-and-handle-model. Same vectors as tests/dom-regression/channel-line-forms-model.mjs (ALL PASS on the real injection.js).
 * Census of the 15 real JSON captures: tests/dom-regression/channel-field-census-results.txt. NOT COMPILED, NOT RUN: no JVM on rig Y (coordinator: run it).
 */
class ChannelLineFormsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun blocks(cfg: Config, title: String, ch: String) = JsonFilter.Blocker(cfg).blocks(JsonFilter.norm(title), JsonFilter.norm(ch))
    @Test fun displayNameHides() { assertTrue(blocks(Config(hideChannels = listOf("Marques Brownlee")), "Phone review", "Marques Brownlee")) }
    @Test fun handleAndUcLinesNeverMatchTheDisplayName_todaysBehaviour() {
        assertFalse(blocks(Config(hideChannels = listOf("@mkbhd")), "Phone review", "Marques Brownlee"))
        assertFalse(blocks(Config(hideChannels = listOf("UCBJycsmduvYEL83R_U4JriQ")), "Phone review", "Marques Brownlee"))
    }
    @Test fun wholeWordNameAlsoHidesLongerNames() {
        assertTrue(blocks(Config(hideChannels = listOf("TED")), "x", "TED-Ed")); assertTrue(blocks(Config(hideChannels = listOf("Some Channel")), "x", "Some Channel 2"))
    }
    @Test fun nfdLineMatchesNfcNameAndPlainMatchesAccented() {
        assertTrue(blocks(Config(hideChannels = listOf("Nha\u0323c Vie\u0323t")), "x", "Nh\u1EA1c Vi\u1EC7t")); assertTrue(blocks(Config(hideChannels = listOf("Nhac Viet")), "x", "Nh\u1EA1c Vi\u1EC7t"))
    }
    @Test fun renamedChannelStopsMatching() { assertFalse(blocks(Config(hideChannels = listOf("Old Name")), "x", "New Name")) }
    @Test fun cardWithoutChannelTextIsKeptByHideChannelAndBlockedByShowChannel() {
        assertFalse(blocks(Config(hideChannels = listOf("Marques Brownlee")), "short clip", ""))
        assertTrue(blocks(Config(showChannels = listOf("Marques Brownlee")), "short clip", ""))
    }
}
