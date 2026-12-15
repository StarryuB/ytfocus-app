package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lane/fuzz-ytf. Config.toJson() is spliced into <script id="ytf-js">. org.json only escapes "</", so a keyword such as
 * "<!--<script>" puts the HTML parser into script-data-double-escaped state: the payload's own </script> no longer closes it
 * and the rest of the page (and ytf-js itself) is swallowed. Reproduced with jsdom/parse5 on 2026-12-07 (tests/dom-regression/script-escape-test.mjs).
 * SYNTHETIC keywords. Written, NOT yet run (gradle paused on rig-a).
 */
class ConfigScriptSafeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val hostile = listOf("<!--<script>", "<!-- <SCRIPT ", "a<!--b<ScRiPt c", "</script>", "<script>", "<!--", "\u2028\u2029", "\"};alert(1);//", "\\", "\u0000")

    @Test fun jsonHasNoHtmlParserTriggersInsideScript() {
        for (k in hostile) {
            val c = Config(keywords = listOf(k), hideChannels = listOf(k), showKeywords = listOf(k), showChannels = listOf(k))
            val j = c.toJson()
            assertFalse("raw '<' left in script body for ${k.toByteArray().toList()}", j.contains('<'))
        }
    }

    /* The list travels as canonical lines (JsonFilter.packForPage, flagged by "kwp"), so the value that has to survive the
       escaping is the canonical line, not the raw text: the same normalisation the page would have applied to it anyway. */
    @Test fun escapingKeepsTheValuesIntact() {
        for (k in hostile) {
            val o = org.json.JSONObject(Config(keywords = listOf(k)).toJson())
            assertEquals("kwp marks the packed lists", 1, o.getInt("kwp"))
            val kw = JsonFilter.Kw(k)
            val arr = o.getJSONArray("keywords")
            /* a line that normalises to nothing (a lone line separator, a NUL) is dropped by the packer, not corrupted */
            if (kw.phrase.isEmpty()) assertEquals("empty line kept for ${k.toByteArray().toList()}", 0, arr.length())
            else assertEquals(kw.canonical(), arr.getString(0))
        }
    }

    @Test fun payloadStillParsesWithOtherFields() {
        val o = org.json.JSONObject(Config(keywords = listOf("<!--<script>")).toJson())
        assertTrue(o.getBoolean("hideHome"))
    }

    @Test fun wrongShapedTopicsJsonNeverThrows() {
        val bad = listOf("{}", "[1,2]", "[null]", "[[]]", "\"x\"", "123", "[{\"keywords\":\"abc\"}]", "[{\"name\":{},\"keywords\":[null,1,[2]]}]", "[{", "\u0000", "[" + "{\"name\":\"a\"},".repeat(20000) + "{}]")
        for (s in bad) {
            val t = Topics.fromJson(s)
            Topics.compile(Config(), t)
            Topics.append(s, Topic("n"))
        }
    }
}
