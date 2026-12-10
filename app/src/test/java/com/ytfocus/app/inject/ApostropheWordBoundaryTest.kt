package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Apostrophe word-boundary vectors. Same table as tests/dom-regression/word-boundary-apostrophe-model.mjs (which runs the real
 * injection.js norm and wordHit). The apostrophe and U+2019 are word separators, so "=dev" matches "DEV's". JS and Kotlin must agree.
 * Not verified: JVM (written on a rig without gradle).
 */
class ApostropheWordBoundaryTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val cases = listOf(
        Triple("DEV's Expertise", "dev", true),
        Triple("dev's", "dev", true),
        Triple("dev's", "s", true),
        Triple("devs", "dev", false),
        Triple("don't stop", "dont", false),
        Triple("don't stop", "don", true),
        Triple("don't stop", "t", true),
        Triple("l'\u00e9t\u00e9", "l", true),
        Triple("l'\u00e9t\u00e9", "ete", true),
        Triple("l'\u00e9t\u00e9", "lete", false),
        Triple("O'Reilly", "reilly", true),
        Triple("O'Reilly", "o", true),
        Triple("O'Reilly", "oreilly", false),
        Triple("DEV\u2019s Expertise", "dev", true),
        Triple("DEV\u2019s Expertise", "dev's", true),
        Triple("O\u2019Reilly", "reilly", true),
        Triple("dev_ops", "dev", true),
        Triple("dev-ops", "dev", true),
        Triple("devops", "dev", false),
    )

    @Test fun wordHitTreatsApostropheAsSeparator() {
        for ((hay, kw, want) in cases)
            assertEquals("hay=$hay kw=$kw", want, JsonFilter.wordHit(JsonFilter.norm(kw), JsonFilter.norm(hay)))
    }

    @Test fun kwMatchesEqualsDevOnChannelName() {
        assertEquals(true, JsonFilter.Kw("=dev").matches(JsonFilter.norm("DEV's Expertise")))
        assertEquals(false, JsonFilter.Kw("=dev !dev's").matches(JsonFilter.norm("DEV's Expertise")))
    }
}
