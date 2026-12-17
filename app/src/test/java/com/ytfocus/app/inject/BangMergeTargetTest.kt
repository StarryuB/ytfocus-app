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

    /* The two strings the fuzz fixture disagreed on, with the expectation written from the law rather than read off the
       code. Each has three numbers behind it: the old fixture's answer (generated before any change today), the answer of
       the code at 99b4b88, and the answer of the corrected reference.
         "=#học !ờ" against "ăn #học": old 0, code 1, reference 1. The phrase "#học" is in the title, and the exclusion
         "ờ" carries an accent of its own, so under the accent rule of 2026-12-17 it is compared against the exact form
         and does not hit. The old expectation came from folding the exclusion to "o", which hits almost any Vietnamese
         title - the law that forces this flip is "an accented exclusion matches its own accents only".
         "=ﬁ !=ﬁ !^" against ":v  ừ ﬁ": old 0, code 0, reference 0 - no flip. The intermediate build answered 1, because
         the punctuation-only bang was appended to the exclusion "ﬁ" instead of to the phrase; with the phrase "ﬁ !^"
         nothing matches. The law is "a bang followed by punctuation alone stays part of the phrase". */
    @Test fun theTwoStringsTheFuzzFixtureDisagreedOn() {
        assertTrue("the phrase is in the title and the accented exclusion misses", JsonFilter.Kw("=#h\u1ecdc !\u1edd").matches("\u0103n #h\u1ecdc"))
        assertFalse("a different title, and the phrase is not there", JsonFilter.Kw("=#h\u1ecdc !\u1edd").matches("\u0103n ng\u1ee7"))
        assertFalse("a second exclusion that really does carry a different accent", JsonFilter.Kw("=#h\u1ecdc !\u1edf").matches("\u0103n #h\u1ecdc \u1edf nh\u00e0"))
        assertFalse("the phrase is 'fi !^', not 'fi'", JsonFilter.Kw("=\ufb01 !=\ufb01 !^").matches(":v  \u1eeb \ufb01"))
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
