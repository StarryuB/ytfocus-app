package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Import and export of the keyword box: what a file holds, what comes back, and what is refused.
 * The editor's warnings for a "re:" line are checked here too (KeywordLint).
 */
class KeywordIoTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val box = listOf("nhạc tre", "=game", "#shorts", "#@Kênh A", "prank")

    @Test fun exportThenImportKeepsEveryLine() {
        val text = KeywordIo.exportText(box)
        assertTrue("the header names the format", text.startsWith(KeywordIo.HEADER))
        assertEquals(box, KeywordIo.parseImport(text))
    }

    @Test fun importDropsCommentsAndBlanksButNotAHashKeyword() {
        val file = """
            # YTFocus keyword list
            ## another comment

            nhạc tre
            #shorts
            #@Kênh A
            prank
        """.trimIndent()
        assertEquals(listOf("nhạc tre", "#shorts", "#@Kênh A", "prank"), KeywordIo.parseImport(file))
    }

    @Test fun importDeduplicatesLikeTheBox() {
        val file = "nhạc tre\nNhạc Tre\nnhac tre\n=game\n=game"
        assertEquals("the box's own rule: NFKC, case and spacing fold, accents stay apart", listOf("nhạc tre", "nhac tre", "=game"), KeywordIo.parseImport(file))
    }

    @Test fun jsonEnvelopeRoundTrips() {
        val json = KeywordIo.exportJson(box)
        assertTrue(KeywordIo.looksJson(json))
        assertEquals(box, KeywordIo.parseImport(json))
        assertNull("another format is not a keyword file", KeywordIo.parseImport("""{"format":"other","lines":["x"]}"""))
    }

    @Test fun brokenJsonIsNotAKeywordList() {
        assertNull(KeywordIo.parseImport("{\"format\":\"ytfocus-keywords\",\"lines\":["))
        assertEquals("a plain text line starting with a brace is text, not JSON", listOf("{not json"), KeywordIo.parseImport("{not json"))
    }

    @Test fun aHugeFileIsRefusedBeforeItIsRead() {
        val big = "a".repeat(KeywordIo.MAX_IMPORT_BYTES + 1)
        assertNull(KeywordIo.parseImport(big))
    }

    @Test fun mergeReplacesOrAppends() {
        val imported = listOf("prank", "asmr")
        assertEquals(imported, KeywordIo.merge(box, imported, KeywordIo.Merge.REPLACE))
        assertEquals(listOf("nhạc tre", "=game", "#shorts", "#@Kênh A", "prank", "asmr"), KeywordIo.merge(box, imported, KeywordIo.Merge.APPEND))
    }

    @Test fun mergeRespectsTheBoxLimits() {
        val many = (1..KeywordText.MAX_LINES + 50).map { "k$it" }
        assertEquals(KeywordText.MAX_LINES, KeywordIo.merge(emptyList(), many, KeywordIo.Merge.REPLACE).size)
    }

    @Test fun lintWarnsAboutRegexLinesTheMatcherWouldIgnore() {
        assertEquals(listOf(KeywordLint.Issue.REGEX_INVALID), KeywordLint.lint("re:["))
        assertEquals(listOf(KeywordLint.Issue.REGEX_UNSAFE), KeywordLint.lint("re:(a+)+"))
        assertEquals("a usable pattern is not warned about", emptyList<KeywordLint.Issue>(), KeywordLint.lint("re:^top \\d+"))
        assertTrue("an ordinary line is never a regex issue", KeywordLint.lint("game").isEmpty())
    }

    @Test fun scopeLinesAreNotLintedAsKeywords() {
        assertTrue("a #@ line is a scope, not a broken exclusion", KeywordLint.lint("#@Kênh A").isEmpty())
    }

    @Test fun looksJsonIgnoresAByteOrderMarkAndLeadingSpace() {
        assertTrue(KeywordIo.looksJson("\uFEFF  {\"format\":\"ytfocus-keywords\"}"))
        assertFalse(KeywordIo.looksJson("nhạc tre"))
    }
}
