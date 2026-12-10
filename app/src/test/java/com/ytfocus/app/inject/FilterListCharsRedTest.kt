package com.ytfocus.app.inject

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * lane/red-topics, base 70e8586. RED first: FilterList.parse must reject text that carries control characters or lone surrogates
 * in any string a later step splices into the page script, the CSS, or a keyword list.
 * Rule proposed here (author's proposal, main to confirm): reject any Cc code point (U+0000..U+001F, U+007F..U+009F) in every string,
 * except TAB, LF, CR inside "css"; reject any unpaired UTF-16 surrogate in every string.
 * Not compiled or run by the author. Prediction at 70e8586: the "reject" tests fail (parse returns a list); the "accept" guards pass.
 */
class FilterListCharsRedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val sel = """["div.a1"]"""
    private fun selectors(extra: String = sel) =
        FilterList.REQUIRED.joinToString(",") { "\"$it\":$extra" }

    /** A valid list text; [css], [keyword], [presetId], [selector] are spliced in as JSON string CONTENT (already escaped by the caller). */
    private fun text(css: String = "ytm-a{display:none}", keyword: String = "lofi", presetId: String = "p1", selector: String = "div.a1") =
        """{"schema":1,"version":5,"css":"$css","selectors":{${selectors("[\"$selector\"]")}},"presets":[{"id":"$presetId","show":false,"keywords":["$keyword"]}]}"""

    @Test fun baselineParses() {
        assertNotNull(FilterList.parse(text()))
    }

    // ---- control characters ----
    @Test fun rejectsNulInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\u0000fi"))) }
    @Test fun rejectsBellInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\u0007fi"))) }
    @Test fun rejectsC1ControlInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\u0085fi"))) }
    @Test fun rejectsDelInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\u007ffi"))) }
    @Test fun rejectsControlInPresetId() { assertNull(FilterList.parse(text(presetId = "p\\u0001"))) }
    @Test fun rejectsControlInSelector() { assertNull(FilterList.parse(text(selector = "div\\u0000.a1"))) }
    @Test fun rejectsNulInCss() { assertNull(FilterList.parse(text(css = "ytm-a{display:none}\\u0000"))) }
    @Test fun rejectsEscapeInCss() { assertNull(FilterList.parse(text(css = "ytm-a{display:none}\\u001b[0m"))) }

    // ---- lone surrogates ----
    @Test fun rejectsLoneHighSurrogateInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\ud800fi"))) }
    @Test fun rejectsLoneLowSurrogateInKeyword() { assertNull(FilterList.parse(text(keyword = "lo\\udc00fi"))) }
    @Test fun rejectsLoneSurrogateInCss() { assertNull(FilterList.parse(text(css = "ytm-a{display:none}/*\\ud83d*/"))) }
    @Test fun rejectsLoneSurrogateInSelector() { assertNull(FilterList.parse(text(selector = "div\\udc00.a1"))) }
    @Test fun rejectsLoneSurrogateInPresetId() { assertNull(FilterList.parse(text(presetId = "p\\ud800"))) }
    @Test fun rejectsRawLoneSurrogateInText() {
        /* not as a JSON escape: the String itself holds the unpaired surrogate */
        val t = text().replace("lofi", "lo" + '\uD800' + "fi")
        assertNull(FilterList.parse(t))
    }

    // ---- must still be accepted (guards) ----
    @Test fun acceptsTabNewlineCarriageReturnInCss() {
        assertNotNull(FilterList.parse(text(css = "ytm-a{\\n\\tdisplay:none\\r\\n}")))
    }
    @Test fun acceptsVietnameseAndEmojiPairInKeyword() {
        assertNotNull(FilterList.parse(text(keyword = "nh\\u1ea1c \\ud83d\\ude00")))   /* valid surrogate pair */
    }
}
