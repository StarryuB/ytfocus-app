package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The shared rule vectors (tests/fixtures/kw-rules-vectors.json) through JsonFilter.Blocker: the same table runs through
 * injection.js cardBlocked in tools/kw-rules-vectors-test.js, so the two layers cannot drift. Vietnamese folding, the
 * whole-word option, regex lines and per-channel scopes all appear here.
 */
class KeywordRuleVectorsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val fx = JSONObject(File("../tests/fixtures/kw-rules-vectors.json").readText())

    @Test fun everyVectorMatchesItsExpectedAnswer() {
        val cases = fx.getJSONArray("cases")
        assertTrue("the vector file must not be empty", cases.length() >= 40)
        for (i in 0 until cases.length()) {
            val o = cases.getJSONObject(i)
            val lines = o.optJSONArray("lines")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: listOf(o.optString("kw"))
            val opts = o.optJSONObject("opts")
            val cfg = Config(
                keywords = lines,
                kwWord = opts?.optBoolean("word") ?: false,
                kwRegex = opts?.optBoolean("regex") ?: true,
                kwViIy = opts?.optBoolean("viIy") ?: false
            )
            val bl = JsonFilter.Blocker(cfg)
            val got = bl.blocks(bl.norm(o.optString("title")), bl.norm(o.optString("channel")))
            assertEquals("case: " + o.getString("name"), o.getBoolean("blocked"), got)
        }
    }

    /** A channel-scoped line must not become a global one when the card carries no channel. */
    @Test fun aScopedLineNeverBlocksWithoutAChannel() {
        val bl = JsonFilter.Blocker(Config(keywords = listOf("#@Some Chan", "prank")))
        assertEquals(false, bl.blocks(bl.norm("prank video"), ""))
        assertEquals(true, bl.blocks(bl.norm("prank video"), bl.norm("Some Chan")))
    }

    /** The three options reach the page: Config.toJson is what injection.js reads. */
    @Test fun optionsAreSerialized() {
        val o = JSONObject(Config(kwWord = true, kwRegex = false, kwViIy = true).toJson())
        assertEquals(true, o.getBoolean("kwWord"))
        assertEquals(false, o.getBoolean("kwRegex"))
        assertEquals(true, o.getBoolean("kwViIy"))
        val d = JSONObject(Config().toJson())
        assertEquals(false, d.getBoolean("kwWord"))
        assertEquals(true, d.getBoolean("kwRegex"))
        assertEquals(false, d.getBoolean("kwViIy"))
    }

    /** The options are not hide toggles: the toggle count and the Hide page stay as they were. */
    @Test fun optionsAreNotHideToggles() {
        assertEquals(29, Config.TOGGLE_FIELDS.size)
        assertTrue(Config.TOGGLE_FIELDS.none { it == "kwWord" || it == "kwRegex" || it == "kwViIy" })
    }
}
