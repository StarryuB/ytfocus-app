package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A bang starts an exclusion only when what follows it holds a letter or a digit; a bang followed by punctuation alone
 * is not an exclusion. Where that punctuation then goes is the point of this file: the owner's rule (2026-12-17) says it
 * stays part of the KEYWORD, and until this fix both layers appended it to whatever came last, which for
 * "=a !nba !^" was the exclusion "nba". The keyword then kept the phrase "a" and an exclusion "nba !^", so it matched
 * more than the rule allows: it hid "a song" and did not exclude anything.
 *
 * Same change in JsonFilter.kt and in parseKw (injection.js); tools/fuzz/ref.py carries the rule for the fuzz fixture.
 */
class BangMergeTargetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun aBangWithOnlyPunctuationGoesIntoThePhrase() {
        assertFalse("phrase is 'a !^', so a plain 'a song' is not a hit", JsonFilter.Kw("=a !nba !^").matches("a song"))
        assertFalse("the real exclusion still excludes", JsonFilter.Kw("=a !nba !^").matches("a !^ nba"))
        assertTrue("with no punctuation bang the exclusion behaves as before", JsonFilter.Kw("=a !nba").matches("a song"))
        assertFalse("and still excludes", JsonFilter.Kw("=a !nba").matches("a nba"))
    }

    @Test fun aBangWithNothingAfterItIsStillDropped() {
        assertTrue(JsonFilter.Kw("=a !").matches("a song"))
        assertTrue(JsonFilter.Kw("=a ! ").matches("a song"))
    }

    /* The selectors are presentation, so they never reach the parse either: the phrase of a keyword typed with them is
       the same phrase without them. */
    @Test fun theSelectorsDoNotSurviveTheParse() {
        assertEquals("đồng❤", JsonFilter.Kw("=\u0110\u1ed3ng\u2764\uFE0F").phrase)
        assertEquals(JsonFilter.Kw("=\u0110\u1ed3ng\u2764").phrase, JsonFilter.Kw("=\u0110\u1ed3ng\u2764\uFE0F").phrase)
        assertTrue(JsonFilter.Kw("=\u0110\u1ed3ng\u2764").matches("\u0110\u1ed3ng\u2764\uFE0F"))
    }
}
