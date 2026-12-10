package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lane/topics-compile-and-limits-edge-model. Measured with tests/dom-regression/compile-payload-measure.mjs: compile() has no distinct, so a line that is in
 * several enabled topics counts every time against MAX_COMPILED (20,000 lines) and MAX_COMPILED_CHARS (256 KiB), and the tail (other topics' unique keywords) is dropped.
 * 11 topics with the same 2000 lines + a 12th with one new keyword: 22001 lines, the new keyword is cut (node: kept=false; with distinct: kept=true).
 * NOT COMPILED, NOT RUN: no JVM on rig Y (coordinator: run it).
 */
class TopicsCompileDedupeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val same = (0 until 2000).map { "kw" + it.toString().padStart(4, '0') }
    private fun t(n: String, k: List<String>, show: Boolean = false) = Topic(n, show, true, k, emptyList(), "", n)
    private fun topics() = (0 until 11).map { t("T$it", same) } + t("U", listOf("zzunique"))
    @Test fun aKeywordRepeatedInManyTopicsDoesNotPushAUniqueOneOverTheCap() {
        val c = Topics.compile(Config(), topics())
        assertTrue("zzunique must survive", "zzunique" in c.keywords)
        assertEquals("each repeated line is kept once", 2001, c.keywords.size)
    }
    @Test fun sameForShowTopics() {
        val c = Topics.compile(Config(), (0 until 11).map { t("T$it", same, true) } + t("U", listOf("zzunique"), true))
        assertTrue("zzunique" in c.showKeywords); assertEquals(2001, c.showKeywords.size)
    }
    @Test fun firstSpellingStaysAndAccentsStayDistinct() {
        val c = Topics.compile(Config(), listOf(t("A", listOf("Lofi", "tieng")), t("B", listOf("lofi", "tiếng"))))
        assertEquals(listOf("Lofi", "tieng", "tiếng"), c.keywords)
    }
    @Test fun noDuplicatesMeansNoChange() {
        val c = Topics.compile(Config(keywords = listOf("a")), listOf(t("A", listOf("b", "c"))))
        assertEquals(listOf("a", "b", "c"), c.keywords)
    }
}
