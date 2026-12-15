package com.ytfocus.app.inject

import com.ytfocus.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** lane/fuzz-ytf: keyword box limits (the owner's decision via Main 2026-12-07 21:20): 2000 lines, 200 characters (code points) per line, cut on save. SYNTHETIC. Written, NOT yet run. */
class KeywordLimitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun constants() { assertEquals(2000, KeywordText.MAX_LINES); assertEquals(200, KeywordText.MAX_LINE_CHARS) }
    @Test fun moreThan2000LinesAreCut() {
        val l = KeywordText.lines((0 until 3000).joinToString("\n") { "k$it" })
        assertEquals(2000, l.size); assertEquals("k1999", l.last())
    }
    @Test fun exactly2000LinesAreKept() { assertEquals(2000, KeywordText.lines((0 until 2000).joinToString("\n") { "k$it" }).size) }
    @Test fun blankLinesDoNotCountTowardsTheLimit() {
        assertEquals(2000, KeywordText.lines((0 until 2000).joinToString("\n\n\n") { "k$it" }).size)
    }
    @Test fun longLineIsCutToTwoHundredCodePoints() {
        val l = KeywordText.lines("a".repeat(500)); assertEquals(200, l[0].length)
    }
    @Test fun surrogatePairsAreNeverSplit() {
        val s = "\uD83C\uDFAE".repeat(250)   // 250 code points, 500 chars
        val l = KeywordText.lines(s)[0]
        assertEquals(200, l.codePointCount(0, l.length)); assertEquals(400, l.length)
        assertFalse(Character.isHighSurrogate(l.last()))
    }
    @Test fun shortLinesAreUntouched() { assertEquals(listOf("=game !nba"), KeywordText.lines("=game !nba")) }
    @Test fun overLimitReportsBothCases() {
        assertFalse(KeywordText.overLimit("a\nb"))
        assertTrue(KeywordText.overLimit("a".repeat(201)))
        assertTrue(KeywordText.overLimit((0 until 2001).joinToString("\n") { "k$it" }))
        assertFalse(KeywordText.overLimit("a".repeat(200)))
    }
    @Test fun clampIsIdempotentAndBounded() {
        val big = (0 until 5000).joinToString("\n") { "x".repeat(300) + it }
        val c = KeywordText.clamp(big)
        assertEquals(c, KeywordText.clamp(c))
        /* two caps, the smaller result wins: at most MAX_LINES lines AND at most MAX_BOX_CHARS in total (each line counts length + 3). 200-character lines cost 203 each, so the size cap gives 1291 lines, not 2000. */
        val n = c.split("\n").size
        assertTrue("at most 2000 lines: $n", n <= KeywordText.MAX_LINES)
        assertTrue("at most 262144 in total", c.split("\n").sumOf { it.length + 3L } <= KeywordText.MAX_BOX_CHARS)
        assertEquals("200-character lines are bound by the size cap", KeywordText.MAX_BOX_CHARS / 203, n)
        assertTrue(c.split("\n").all { it.length <= 200 })
        assertFalse(KeywordText.overLimit(c))
        val shortLines = KeywordText.clamp((0 until 5000).joinToString("\n") { "k$it" })
        assertEquals("short lines are bound by the 2000-line cap", 2000, shortLines.split("\n").size)
        assertFalse(KeywordText.overLimit(shortLines))
    }
    @Test fun storedKeywordsAreClamped() = runBlocking {
        val dir = Files.createTempDirectory("ytf-kw").toFile(); val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val ds = SettingsStore.open(File(dir, "p.preferences_pb"), scope)
            SettingsStore.setKeywords(ds, (0 until 4000).joinToString("\n") { "y".repeat(400) })
            val raw = SettingsStore.rawKeywordsFlow(ds).first()
            assertTrue("at most 2000 lines: ${raw.size}", raw.size <= KeywordText.MAX_LINES); assertTrue(raw.all { it.length <= 200 })
            assertTrue("at most 262144 in total (length + 3 per line)", raw.sumOf { it.length + 3L } <= KeywordText.MAX_BOX_CHARS)
            assertEquals("400-character lines are cut to 200 and then bound by the size cap", KeywordText.MAX_BOX_CHARS / 203, raw.size)
            assertTrue("stored text itself is bounded", (ds.data.first()[SettingsStore.KEYWORDS] ?: "").length <= KeywordText.MAX_BOX_CHARS)
        } finally { scope.cancel(); dir.deleteRecursively() }
    }
}
