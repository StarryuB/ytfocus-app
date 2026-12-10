package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Topics list subtitle ("mode, N keywords, M channels"): the number is joined to its noun with U+00A0 so a line never ends in a lone number
 * ("Show only, 44 keywords, 0" then "channels"). Only the first space after a run of digits changes; the plural strings are untouched.
 * Measure (tools/vi-largefont-measure.py, "Topics list subtitle"): a number is left at a line end in 48 of 80 subtitles, 0 of 80 with U+00A0.
 * NOT COMPILED, NOT RUN (gradle is paused). It fails on purpose until the function and the builder exist.
 */
class NbspSubtitleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val nb = "\u00A0"

    @Test fun joinsTheNumberToItsNounEnglish() {
        assertEquals("44${nb}keywords", nbspAfterNumber("44 keywords"))
        assertEquals("1${nb}keyword", nbspAfterNumber("1 keyword"))
        assertEquals("0${nb}channels", nbspAfterNumber("0 channels"))
        assertEquals("1234567${nb}channels", nbspAfterNumber("1234567 channels"))
    }

    @Test fun joinsTheNumberToItsNounVietnamese() {
        assertEquals("44${nb}từ khóa", nbspAfterNumber("44 từ khóa"))     /* only the first space */
        assertEquals("0${nb}kênh", nbspAfterNumber("0 kênh"))
    }

    @Test fun changesOnlyTheFirstSpaceAfterDigits() {
        assertEquals("keywords", nbspAfterNumber("keywords"))
        assertEquals("", nbspAfterNumber(""))
        assertEquals("Show only, 44${nb}keywords, 0 channels", nbspAfterNumber("Show only, 44 keywords, 0 channels"))
        assertEquals("10${nb}20 x", nbspAfterNumber("10 20 x"))
        assertEquals("a, b", nbspAfterNumber("a, b"))
        assertEquals("12,5 x", nbspAfterNumber("12,5 x").replace(nb, " "))
        assertTrue(!nbspAfterNumber("3 x").contains(" "))
    }

    @Test fun theSubtitleBuilderUsesItOnBothCounts() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
        assertTrue(s.contains("funnbspAfterNumber(s:String):String"))
        assertTrue(s.contains("nbspAfterNumber(res.getQuantityString(R.plurals.topic_n_keywords,t.keywords.size,t.keywords.size))"))
        assertTrue(s.contains("nbspAfterNumber(res.getQuantityString(R.plurals.topic_n_channels,t.channels.size,t.channels.size))"))
    }
}
