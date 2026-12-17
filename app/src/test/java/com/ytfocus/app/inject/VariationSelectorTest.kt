package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * U+FE0E and U+FE0F choose how a character is DRAWN, not what it is: "❤" and "❤️" are the same heart, the way "hoà" and
 * "hòa" are the same word. Owner's decision, 2026-12-17, after this case came up in PropKwTest: the accented keyword
 * "=Đồng❤" missed the title "Đồng❤️" because norm() dropped the selector and normExact() kept it, so the folded and the
 * exact form of the same text disagreed.
 *
 * Scope: these two code points only, in both forms, in both layers (JsonFilter.kt and injection.js). No other Cf
 * character and no other emoji rule changes.
 *
 * Not covered, and deliberately not asserted either way - the exact-word boundary rule treats symbols as non-word
 * characters, so today "=Đồng" matches "Đồng❤️" and "=❤" matches "❤️🔥". That is older than this change and changing it
 * means deciding that emoji are word characters, which is a wider rule than the selectors. Reported, not decided here.
 */
class VariationSelectorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun m(kw: String, title: String) = JsonFilter.Kw(kw).matches(title)

    @Test fun bothFormsIgnoreTheSelector() {
        assertEquals("norm drops U+FE0F", JsonFilter.norm("\u2764"), JsonFilter.norm("\u2764\uFE0F"))
        assertEquals("norm drops U+FE0E", JsonFilter.norm("\u2764"), JsonFilter.norm("\u2764\uFE0E"))
        assertEquals("normExact drops U+FE0F", JsonFilter.normExact("\u2764"), JsonFilter.normExact("\u2764\uFE0F"))
        assertEquals("normExact drops U+FE0E", JsonFilter.normExact("\u2764"), JsonFilter.normExact("\u2764\uFE0E"))
        assertEquals(
            "normExact on a word plus an emoji",
            JsonFilter.normExact("\u0110\u1ed3ng\u2764"),
            JsonFilter.normExact("\u0110\u1ed3ng\u2764\uFE0F")
        )
    }

    @Test fun theAccentedKeywordMatchesEitherPresentation() {
        assertTrue("keyword without the selector, title with it", m("=\u0110\u1ed3ng\u2764", "\u0110\u1ed3ng\u2764\uFE0F"))
        assertTrue("keyword with the selector, title without it", m("=\u0110\u1ed3ng\u2764\uFE0F", "\u0110\u1ed3ng\u2764"))
        assertTrue("unaccented keyword still folds", m("\u0111\u1ed3ng", "\u0110\u1ed3ng\u2764\uFE0F"))
        assertTrue("text presentation on both sides", m("=\u2764\uFE0E", "\u2764\uFE0F"))
    }

    /* Negative side: the rule is about the two selectors, not about emoji in general. A different emoji is a different
       title and must stay one, so a change that starts ignoring emoji everywhere goes red here. */
    @Test fun aDifferentEmojiIsStillADifferentText() {
        assertNotEquals("orange heart is not a red heart", JsonFilter.norm("\u2764"), JsonFilter.norm("\uD83E\uDDE1"))
        assertFalse("a different emoji must not match", m("=\uD83E\uDDE1", "\u0110\u1ed3ng\u2764\uFE0F"))
        assertFalse("a different emoji must not match, keyword side", m("=\u2764", "\u0110\u1ed3ng\uD83E\uDDE1"))
        assertNotEquals("heart on fire is not a heart", JsonFilter.norm("\u2764"), JsonFilter.norm("\u2764\uFE0F\u200D\uD83D\uDD25"))
    }
}
