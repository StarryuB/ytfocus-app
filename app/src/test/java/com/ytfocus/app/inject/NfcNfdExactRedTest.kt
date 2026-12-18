package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.text.Normalizer
import com.ytfocus.app.proxy.IsolatedFilterState

/**
 * (5) lane/red-5, base a042f15. Property: a `=exact` keyword matches a Vietnamese title the same way whether title and keyword are NFC or NFD.
 * Read at a042f15: JsonFilter.norm() runs NFKD and folds combining marks after Latin/Greek/Cyrillic; wordHit() is exact-word by code point.
 * Prediction: PASS on the NFC/NFD tests; the "d with stroke" test is the one I am unsure of (đ has no decomposition, so norm may keep it as đ
 * while "d" will not match it): written as documented behaviour "đ is not d", marked [UNSURE]. The injection.js mirror is NOT covered here:
 * the same cases must be run in the page script before claiming parity. SYNTHETIC titles. Not compiled or run by the author.
 */
class NfcNfdExactRedTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    private fun hidden(keyword: String, title: String): Boolean {
        FilterConfig.update(Config(keywords = listOf(keyword)))
        val s = """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"$title"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}]}"""
        JsonFilter.resetEmptyStreak()
        return !JsonFilter.process(s).contains(title)
    }
    private val title = "Tuyển tập nhạc Việt hay nhất"

    @Test fun fixtureReallyDiffersInBytes() { assertFalse(nfc(title) == nfd(title)); assertEquals(nfc(title), nfc(nfd(title))) }
    @Test fun nfcKeywordNfcTitle() = assertTrue(hidden(nfc("=nhạc"), nfc(title)))
    @Test fun nfcKeywordNfdTitle() = assertTrue(hidden(nfc("=nhạc"), nfd(title)))
    @Test fun nfdKeywordNfcTitle() = assertTrue(hidden(nfd("=nhạc"), nfc(title)))
    @Test fun nfdKeywordNfdTitle() = assertTrue(hidden(nfd("=nhạc"), nfd(title)))
    @Test fun multiMarkLettersMatchInBothForms() { // ệ = e + circumflex + dot below
        assertTrue(hidden(nfc("=việt"), nfc(title))); assertTrue(hidden(nfd("=việt"), nfc(title))); assertTrue(hidden(nfc("=việt"), nfd(title)))
    }
    @Test fun unaccentedKeywordMatchesAccentedTitleAsDocumented() { // task text: "nhac" matches "nhạc"
        assertTrue(hidden("=nhac", nfc(title))); assertTrue(hidden("=nhac", nfd(title)))
    }
    @Test fun wordBoundaryHoldsInBothForms() { // "=nhạc" must not match "nhạcsĩ" (one word), in NFC or NFD
        assertFalse(hidden(nfc("=nhạc"), nfc("Gặp nhạcsĩ hôm nay"))); assertFalse(hidden(nfd("=nhạc"), nfd("Gặp nhạcsĩ hôm nay")))
    }
    /* Re-pinned 2026-12-17, with the rule named: an accented keyword matches its OWN accents only, so "=nhạc" and "Nhắc"
       are different words and the item stays. Until this date norm() folded every mark, both became "nhac", and this case
       asserted the opposite - that was the old rule, not an invariant. The three lines under it are the controls: a
       different tone must miss, the same tone must hit, and a different tone POSITION inside a diphthong must hit
       (hòa/hoà), which is the decision the owner made the same day. */
    @Test fun differentToneIsADifferentWordOrNot() {
        assertFalse(hidden(nfc("=nhạc"), nfc("Nhắc lại bài cũ")))
        assertTrue(hidden(nfc("=nhạc"), nfc("Nhạc hay")))
        assertTrue(hidden(nfc("=hoà"), nfc("Hòa bình")))
        assertTrue(hidden(nfc("=hòa"), nfc("Hoà bình")))
    }
    @Test fun dWithStrokeFoldsToPlainD() { // decided: matching is accent-insensitive, đ/Đ fold to d (JsonFilter.norm)
        assertTrue(hidden("=dem", nfc("Đêm nay ai đưa em về")))
    }
    @Test fun latinWordBoundaryUnchanged() { assertFalse(hidden("=game", "gamer news")); assertTrue(hidden("=game", "game news")) }
    @Test fun channelNameInNfdMatchesNfcHideChannel() {
        FilterConfig.update(Config(hideChannels = listOf(nfc("Nhạc Việt"))))
        val s = """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"t"}]},"ownerText":{"runs":[{"text":"${nfd("Nhạc Việt")}"}]}}}]}"""
        assertFalse(JsonFilter.process(s).contains("\"t\""))
    }
}
