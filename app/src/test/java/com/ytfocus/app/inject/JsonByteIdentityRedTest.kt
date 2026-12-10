package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import com.ytfocus.app.proxy.IsolatedFilterState

/**
 * (2) lane/red-5, base a042f15. Property: when no card is hidden, JsonFilter.process returns the input string unchanged (same chars), including
 * odd key order, escapes, \u sequences, whitespace and big numbers. Read at a042f15: processChecked returns the original jsonText when
 * removed == 0 && !cut, so the org.json round trip (which would reorder keys and rewrite numbers) is skipped. Prediction: PASS on all
 * (guards). They go RED only if someone changes the early return to "always re-serialise". Also pins processInitialData (no endscreen/autoplay).
 * SYNTHETIC JSON. Not compiled or run by the author.
 */
class JsonByteIdentityRedTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val isolated = IsolatedFilterState()
    @Before fun reset() { JsonFilter.resetEmptyStreak() }

    private fun video(t: String) = """{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"$t"}]},"ownerText":{"runs":[{"text":"Chan"}]}}}"""
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("zzzznomatch"), hideChannels = listOf("nobody"), hideShorts = true, hideMixes = true, hidePlaylist = true))

    private val samples = mapOf(
        "keys out of order, spaces" to """  { "z":1,"a" : [ ${video("Hello")} ] ,  "m":{"b":2,"a":1}}  """,
        "escapes" to """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"a\"b\\c\/d\n\t"}]}}}]}""",
        "unicode escapes" to """{"contents":[{"videoRenderer":{"videoId":"v","title":{"runs":[{"text":"Nh\u1ea1c \ud83d\ude00"}]}}}]}""",
        "big and odd numbers" to """{"n":12345678901234567890123,"f":1.0E+2,"g":0.10,"h":-0,"contents":[${video("x")}]}""",
        "duplicate-looking nulls and empties" to """{"contents":[${video("x")}],"e":{},"l":[],"nul":null,"t":true}""",
        "raw non-ascii" to """{"contents":[${video("Nhạc Việt 日本語")}]}"""
    )

    @Test fun processReturnsTheSameStringWhenNothingIsHidden() {
        cfg()
        for ((name, s) in samples) assertEquals("process: $name", s, JsonFilter.process(s))
    }
    @Test fun processChecked_reportsNothingFiltered() {
        cfg()
        for ((name, s) in samples) { val o = JsonFilter.processChecked(s); assertEquals("text: $name", s, o.text); assertEquals("filtered flag (true = the filter ran, even when it hid nothing): $name", true, o.filtered) }
    }
    @Test fun exemptShowOnShowOnlyConfigIsAlsoIdentical() {
        FilterConfig.update(Config(showKeywords = listOf("kotlin")))
        for ((name, s) in samples) assertEquals("exempt: $name", s, JsonFilter.process(s, exemptShow = true))
    }
    @Test fun initialDataIsIdenticalWithoutEndscreenOrAutoplay() {
        cfg()
        for ((name, s) in samples) assertEquals("initialData: $name", s, JsonFilter.processInitialData(s))
    }
    /** control: the same config does change a body that holds a matching card, so the tests above are not vacuous. */
    @Test fun controlAHiddenCardChangesTheText() {
        FilterConfig.update(Config(keywords = listOf("spam")))
        val s = """{"contents":[${video("spam spam")},${video("ok")}]}"""
        assert(JsonFilter.process(s) != s)
    }
}
