package com.ytfocus.app.inject

import java.text.Normalizer
import org.junit.Assert.*
import org.junit.Test

/** Vietnamese typing holes in the keyword and topic-name boxes (static review lane/ime-vi3). */
class ImeVi3Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)

    /** Telex keyboards give NFC, some paste sources give NFD: the same word typed twice in two forms is one keyword. */
    @Test fun dedupeTreatsNfcAndNfdAsTheSameKeyword() {
        val w = "ti\u1ebfng Vi\u1ec7t"
        assertTrue(nfc(w) != nfd(w))
        assertEquals(1, KeywordText.dedupe(listOf(nfc(w), nfd(w))).size)
        assertEquals(listOf(nfc(w)), KeywordText.dedupe(listOf(nfc(w), nfd(w))))
        assertEquals(1, KeywordText.dedupe(listOf("\u0110\u1ea1i h\u1ecdc", "\u0111\u1ea1i h\u1ecdc")).size)
        assertEquals(2, KeywordText.dedupe(listOf("ti\u1ebfng", "tieng")).size)
    }

    /** A 200-code-point cut in decomposed text must not leave a bare base letter whose tone and shape marks were cut off. */
    /* 2026-12-19: text entering the box is composed to NFC before it is measured, so a letter plus its marks is ONE code
       point here: 199 a + e + U+0302 + U+0301 is 205 code points and 203 composed, so the composed letter fits at 200. */
    @Test fun cutNeverSplitsALetterFromItsMarks() {
        val line = "a".repeat(199) + nfd("\u1ebf") + "xyz"          // 199 + e + U+0302 + U+0301 + xyz
        val out = KeywordText.lines(line).single()
        assertEquals("a".repeat(199) + "\u1ebf", out)
        assertTrue(KeywordText.overLimit(line))
        val fits = "a".repeat(197) + nfd("\u1ebf")                   // 198 code points composed: kept whole
        assertEquals("a".repeat(197) + "\u1ebf", KeywordText.lines(fits).single())
        assertFalse(KeywordText.overLimit(fits))
        /* a cluster NFC cannot compose still gets the cluster rule: a + U+0301 + U+0323 stays two code points */
        assertEquals("a".repeat(199), KeywordText.lines("a".repeat(199) + "a\u0301\u0323").single())
        /* the stored-topic reader composes and cuts the same way */
        val j = Topics.toJson(listOf(Topic("n", keywords = listOf(line))))
        assertEquals(listOf("a".repeat(199) + "\u1ebf"), Topics.fromJson(j).single().keywords)
    }

    /** The name box is one line: a pasted line break, a Telex trailing space, NBSP or doubled spaces must not be stored. */
    @Test fun topicNameIsCleanedWhenSaved() {
        val stored = Topic("old", keywords = listOf("k"))
        fun name(s: String) = Topics.mergeText(stored, Topics.TopicText(s, listOf("k"), emptyList())).name
        assertEquals("H\u1ecdc ti\u1ebfng Vi\u1ec7t", name(" H\u1ecdc ti\u1ebfng\nVi\u1ec7t  "))
        assertEquals("a b", name("a\u2028b"))
        assertEquals("a b", name("a\u00A0\u00A0b"))
        assertEquals("a b", name("a  \t b"))
        assertEquals("", name(" \n "))
        assertEquals(Topics.MAX_NAME_CHARS, name("x".repeat(500)).length)
        assertEquals("keywords and channels untouched", listOf("k"), Topics.mergeText(stored, Topics.TopicText("n", listOf("k"), emptyList())).keywords)
    }
}
