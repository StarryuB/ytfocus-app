package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/**
 * lane/fuzz-ytf. Fail-open and bounded time for odd-but-plausible JSON bodies (complements JsonRobustTest, no overlap on
 * truncation / 10k nesting). SYNTHETIC input. Written, NOT yet run (gradle paused).
 */
class JsonProxyFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun cfg() { FilterConfig.update(Config(keywords = listOf("badword"))); JsonFilter.resetEmptyStreak() }
    private fun timed(limitMs: Long, f: () -> Unit) { val t = System.nanoTime(); f(); val ms = (System.nanoTime() - t) / 1_000_000; assertTrue("took $ms ms", ms < com.ytfocus.app.Slow.ms(limitMs)) }
    private fun vid(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""

    @Test fun millionElementArrayIsFilteredFast() = timed(15_000) {
        val sb = StringBuilder("""{"contents":[""")
        for (i in 0 until 300_000) { if (i > 0) sb.append(','); sb.append(if (i % 1000 == 0) vid("badword $i") else """{"x":$i}""") }
        sb.append("]}")
        val out = JsonFilter.process(sb.toString())
        assertFalse(out.contains("badword"))
    }
    @Test fun loneSurrogateEscapesDoNotThrow() {
        val s = """{"contents":[${vid("a \\ud800 b")},${vid("\\udc00 badword \\ud800")}]}"""
        val out = JsonFilter.process(s)
        assertTrue(out.isNotEmpty())
    }
    @Test fun bomAndXssiPrefixesFailOpen() {
        val j = """{"contents":[${vid("badword")}]}"""
        for (p in listOf("\uFEFF", ")]}'\n", "for(;;);")) { val s = p + j; assertEquals(s, JsonFilter.process(s)) }
    }
    @Test fun oddNumbersAndKeysDoNotThrow() {
        for (s in listOf("""{"contents":[1e999,-0,0.0e-9999999,123456789012345678901234567890]}""", """{"":1,"a\u0000b":2,"contents":[${vid("ok")}]}""", "{\"contents\":[" + vid("ok") + "],\"contents\":[" + vid("badword") + "]}"))
            JsonFilter.process(s)
    }
    @Test fun veryLongTitleAndManyKeysStayBounded() = timed(10_000) {
        JsonFilter.process("""{"contents":[${vid("x".repeat(2_000_000) + " badword")}]}""")
        val keys = (0 until 100_000).joinToString(",") { "\"k$it\":$it" }
        JsonFilter.process("{$keys,\"contents\":[${vid("badword")}]}")
    }
    @Test fun processInitialDataAndPlayerAlsoFailOpenOnGarbage() {
        for (g in listOf("", "{", "\u0000", "[[[[", "{\"a\":", "\uD800")) { JsonFilter.processInitialData(g); JsonFilter.processPlayer(g) }
    }
}
