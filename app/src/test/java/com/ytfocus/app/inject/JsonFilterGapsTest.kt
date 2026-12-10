package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** coverage-next-2: direct tests for the five JsonFilter functions the coverage map listed as never named
    (isWordCp, hasPlainVideoLeaf, isReelVideoCard, hasShortsLeaf, shelfText). They were private and are now
    internal, visibility only; source pins prove the call sites still go through them. */
class JsonFilterGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val flat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/JsonFilter.kt") }

    private fun nest(leaf: JSONObject, levels: Int): JSONObject {
        var j = leaf
        for (i in 1..levels) j = JSONObject().put("a", j)
        return j
    }

    /* ---- isWordCp ---- */

    @Test fun isWordCp_lettersDigitsAndMarksAreWord() {
        assertTrue(JsonFilter.isWordCp('a'.code))
        assertTrue(JsonFilter.isWordCp('Z'.code))
        assertTrue(JsonFilter.isWordCp('5'.code))
        assertTrue(JsonFilter.isWordCp(0x0301)) // combining acute: NON_SPACING_MARK
    }

    @Test fun isWordCp_punctuationSpaceAndSymbolsAreNot() {
        assertFalse(JsonFilter.isWordCp(' '.code))
        assertFalse(JsonFilter.isWordCp('-'.code))
        assertFalse(JsonFilter.isWordCp('_'.code)) // connector punctuation: a word boundary here
        assertFalse(JsonFilter.isWordCp(0x1F600)) // emoji: OTHER_SYMBOL
    }

    @Test fun isWordCp_extraMarksTheJvmDoesNotClassify() {
        assertTrue(JsonFilter.isWordCp(0x10D69)) // Garay mark: unassigned on the JVM's Unicode, carried by EXTRA_MARK_CPS
        assertTrue(JsonFilter.isWordCp(0x0897))
    }

    @Test fun isWordCp_wordHitGoesThroughIt() {
        assertEquals(2, SrcPin.count(flat, "isWordCp(hay.codePoint"))
    }

    /* ---- hasPlainVideoLeaf ---- */

    @Test fun hasPlainVideoLeaf_directAndNestedKeys() {
        assertTrue(JsonFilter.hasPlainVideoLeaf(JSONObject().put("videoRenderer", JSONObject())))
        assertTrue(JsonFilter.hasPlainVideoLeaf(JSONObject().put("x", JSONArray().put(JSONObject().put("gridVideoRenderer", JSONObject())))))
        assertFalse(JsonFilter.hasPlainVideoLeaf(null))
        assertFalse(JsonFilter.hasPlainVideoLeaf("str"))
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("foo", 1)))
    }

    @Test fun hasPlainVideoLeaf_shortsSubtreesAreNotEntered() {
        // a Shorts card's inlinePlayerData carries a watchEndpoint payload: descending would misjudge it as a plain video
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("reelItemRenderer", JSONObject().put("videoRenderer", JSONObject()))))
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("shortsLockupViewModel", JSONObject().put("compactVideoRenderer", JSONObject()))))
    }

    @Test fun hasPlainVideoLeaf_videoWithContextNeedsAWatchEndpoint() {
        val withEp = JSONObject().put("videoWithContextRenderer",
            JSONObject().put("navigationEndpoint", JSONObject().put("watchEndpoint", JSONObject())))
        assertTrue(JsonFilter.hasPlainVideoLeaf(withEp))
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("videoWithContextRenderer", JSONObject().put("foo", 1))))
    }

    @Test fun hasPlainVideoLeaf_lockupViewModelOnlyWhenNotAListType() {
        assertTrue(JsonFilter.hasPlainVideoLeaf(JSONObject().put("lockupViewModel", JSONObject().put("contentType", "LOCKUP_CONTENT_TYPE_VIDEO"))))
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("lockupViewModel", JSONObject().put("contentType", "LOCKUP_CONTENT_TYPE_PLAYLIST"))))
        assertFalse(JsonFilter.hasPlainVideoLeaf(JSONObject().put("lockupViewModel", JSONObject().put("contentType", "LOCKUP_CONTENT_TYPE_PODCAST"))))
    }

    @Test fun hasPlainVideoLeaf_depthCapAt8() {
        assertTrue(JsonFilter.hasPlainVideoLeaf(nest(JSONObject().put("videoRenderer", JSONObject()), 8)))
        assertFalse(JsonFilter.hasPlainVideoLeaf(nest(JSONObject().put("videoRenderer", JSONObject()), 9)))
    }

    /* ---- isReelVideoCard ---- */

    @Test fun isReelVideoCard_onlyAReelWatchEndpointCounts() {
        assertFalse(JsonFilter.isReelVideoCard(null))
        assertFalse(JsonFilter.isReelVideoCard(JSONObject()))
        assertTrue(JsonFilter.isReelVideoCard(JSONObject().put("navigationEndpoint", JSONObject().put("reelWatchEndpoint", JSONObject()))))
        assertFalse(JsonFilter.isReelVideoCard(JSONObject().put("navigationEndpoint", JSONObject().put("watchEndpoint", JSONObject()))))
    }

    @Test fun isReelVideoCard_bothCallSitesPinned() {
        assertEquals(3, SrcPin.count(flat, "isReelVideoCard(")) // declaration + the two hideShorts switches
    }

    /* ---- hasShortsLeaf ---- */

    @Test fun hasShortsLeaf_leafKeysAndNesting() {
        assertTrue(JsonFilter.hasShortsLeaf(JSONObject().put("reelItemRenderer", JSONObject())))
        assertTrue(JsonFilter.hasShortsLeaf(JSONObject().put("shortsLockupViewModel", JSONObject())))
        assertTrue(JsonFilter.hasShortsLeaf(JSONObject().put("x", JSONArray().put(JSONObject().put("reelShelfRenderer", JSONObject())))))
        assertFalse(JsonFilter.hasShortsLeaf(null))
        assertFalse(JsonFilter.hasShortsLeaf(JSONObject().put("videoRenderer", JSONObject())))
    }

    @Test fun hasShortsLeaf_iconTypeNaming() {
        assertTrue(JsonFilter.hasShortsLeaf(JSONObject().put("iconType", "TAB_SHORTS")))
        assertFalse(JsonFilter.hasShortsLeaf(JSONObject().put("iconType", "TAB_HOME")))
    }

    @Test fun hasShortsLeaf_depthCapAt8() {
        assertTrue(JsonFilter.hasShortsLeaf(nest(JSONObject().put("reelItemRenderer", JSONObject()), 8)))
        assertFalse(JsonFilter.hasShortsLeaf(nest(JSONObject().put("reelItemRenderer", JSONObject()), 9)))
    }

    /* ---- shelfText ---- */

    @Test fun shelfText_simpleTextRunsAndMissingPieces() {
        assertEquals("", JsonFilter.shelfText(null))
        assertEquals("hi", JsonFilter.shelfText(JSONObject().put("simpleText", "hi")))
        assertEquals("ab", JsonFilter.shelfText(JSONObject().put("simpleText", "").put("runs", JSONArray().put(JSONObject().put("text", "a")).put(JSONObject().put("text", "b")))))
        assertEquals("x", JsonFilter.shelfText(JSONObject().put("runs", JSONArray().put(JSONObject().put("text", "x")).put(5))))
        assertEquals("", JsonFilter.shelfText(JSONObject().put("runs", JSONArray())))
        assertEquals("", JsonFilter.shelfText(JSONObject()))
    }

    @Test fun shelfText_isInaptShelfReadsSubtitleThenTitle() {
        val sub = flat.indexOf("norm(shelfText(s.optJSONObject(\"subtitle\")))")
        val title = flat.indexOf("norm(shelfText(s.optJSONObject(\"title\")))")
        assertTrue(sub >= 0 && title > sub)
    }
}
