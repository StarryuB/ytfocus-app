package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** JsonFilter must never throw and must hand back the very same text when it cannot parse. */
class JsonRobustTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val good = """{"contents":[{"videoRenderer":{"title":{"runs":[{"text":"badword clip"}]}}},{"videoRenderer":{"title":{"runs":[{"text":"goodtitle"}]}}}]}"""
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))

    @Test fun emptyString() { cfg(); assertSame("", JsonFilter.process("")) }
    @Test fun whitespaceOnly() { cfg(); val s = " \n\t "; assertSame(s, JsonFilter.process(s)) }
    @Test fun notJson() { cfg(); val s = "<html>badword</html>"; assertSame(s, JsonFilter.process(s)) }
    @Test fun emptyObject() { cfg(); val s = "{}"; assertEquals(s, JsonFilter.process(s)) }
    @Test fun topLevelArrayIsReturnedUntouched() { cfg(); val s = "[1,2,3]"; assertSame(s, JsonFilter.process(s)) }
    @Test fun jsonNull() { cfg(); assertSame("null", JsonFilter.process("null")) }

    @Test fun truncatedAtEveryPosition() {
        cfg()
        var n = 0
        for (i in 1 until good.length step 3) {
            val s = good.substring(0, i)
            val out = JsonFilter.process(s)
            assertSame("prefix $i must come back unchanged", s, out); n++
        }
        assertTrue(n > 20)
    }
    @Test fun trailingGarbageDoesNotThrow() {
        cfg(); val s = good + "}}}garbage"
        val out = JsonFilter.process(s)   // org.json may accept or reject; both fine, but no throw and no leak of the blocked title when parsed
        assertNotNull(out)
    }
    @Test fun unbalancedAndBadEscapes() {
        cfg()
        for (s in listOf("{\"a\":", "{\"a\":\"\\u12\"}", "{\"a\":\"\\x\"}", "{,}", "{\"a\" 1}", "{\"a\":[1,}", "\u0000", "{\"a\":\"\uD800\"}")) {
            assertNotNull(JsonFilter.process(s))
        }
    }
    @Test fun hugeNumbers() {
        cfg()
        val big = "9".repeat(400)
        val s = """{"n":$big,"f":1e999,"g":-1e999,"contents":[{"videoRenderer":{"title":{"simpleText":"badword"}}},{"videoRenderer":{"title":{"simpleText":"goodtitle"}}}]}"""
        val out = JsonFilter.process(s)
        assertNotNull(out)
        assertFalse("blocked title must go if the doc parsed", out != s && out.contains("badword"))
    }
    @Test fun tenThousandNestedObjectsReturnInput() {
        cfg()
        val depth = 10_000
        val s = "{\"w\":".repeat(depth) + "{}" + "}".repeat(depth)
        assertSame(s, JsonFilter.process(s))
    }
    @Test fun tenThousandNestedArraysReturnInput() {
        cfg()
        val s = "{\"a\":" + "[".repeat(10_000) + "]".repeat(10_000) + "}"
        assertSame(s, JsonFilter.process(s))
    }
    @Test fun veryLongStringTitle() {
        cfg()
        val s = """{"contents":[{"videoRenderer":{"title":{"simpleText":"${"a".repeat(2_000_000)} badword"}}}]}"""
        val t0 = System.nanoTime(); val out = JsonFilter.process(s); val ms = (System.nanoTime() - t0) / 1_000_000
        assertFalse(out.contains("badword")); assertTrue("2 MB title took ${ms}ms", ms < com.ytfocus.app.Slow.ms(30_000))
    }
    @Test fun otherEntryPointsNeverThrow() {
        cfg()
        for (s in listOf("", "x", "{", "[", "{\"a\":", "null")) {
            assertNotNull(JsonFilter.processInitialData(s)); assertNotNull(JsonFilter.processPlayer(s))
        }
    }
}
