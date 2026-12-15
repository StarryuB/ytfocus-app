package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The per-language length guard: what a third language has to pass before it ships, checked for every language in
 * Languages.all, not just Vietnamese (the measured wrap model in tools/vi-largefont-measure.py covers the 320 dp /
 * font scale 2.0 columns for EN and VI; this test is the coarse, language-agnostic rule that runs on every build).
 *
 * 1. Growth budget: a translation may be at most twice the English length, or 14 characters longer, whichever is
 *    bigger. The 14 covers short labels where a ratio means nothing ("Off" -> "Đang tắt"); the 2x catches a
 *    translation that is really a paragraph. Vietnamese passes with margin: its longest row title is 44 characters
 *    against an English 29 (attn_data_saver), budget 58.
 * 2. Line count: a step list or a hint with newlines keeps the same number of lines, so a translation cannot drop a
 *    setup step or glue two together.
 * 3. Nothing is left in English by accident (the product name and a language's own name are the same in every file).
 *
 * A string that legitimately needs more room is a docs/I18N.md decision with its measurement, not a silent exception.
 */
class StringsLengthPerLocaleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun rel(tag: String) = if (tag == "en") "src/main/res/values/strings.xml" else "src/main/res/values-$tag/strings.xml"
    private fun file(tag: String) = listOf(File(rel(tag)), File("app/${rel(tag)}")).first { it.isFile }

    private fun un(s: String) = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&apos;", "'").replace("\\'", "'").replace("\\\"", "\"")

    /** Key to its longest form: for a plural the longest quantity is the worst case, so it is the one measured. */
    private fun texts(tag: String): Map<String, String> {
        val src = file(tag).readText()
        val out = LinkedHashMap<String, String>()
        for (m in Regex("<string\\s+name=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</string>").findAll(src)) out[m.groupValues[1]] = un(m.groupValues[2])
        for (m in Regex("<plurals\\s+name=\"([^\"]+)\"[^>]*>([\\s\\S]*?)</plurals>").findAll(src)) {
            val items = Regex("<item\\s+quantity=\"\\w+\"[^>]*>([\\s\\S]*?)</item>").findAll(m.groupValues[2]).map { un(it.groupValues[1]) }.toList()
            out[m.groupValues[1]] = items.maxByOrNull { it.length } ?: ""
        }
        return out
    }

    /** A string with no words left once the placeholders are removed ("%1$s, %2$s") is the same in every language by design. */
    private fun hasWords(v: String) = v.replace(Regex("%\\d+\\$[sd]|%[sd]"), "").any { it.isLetter() }

    @Test fun everyLanguageFitsTheGrowthBudget() {
        val en = texts("en")
        assertTrue("English strings were read", en.size > 100)
        for (tag in Languages.tags) {
            if (tag == "en") continue
            val other = texts(tag)
            for ((k, v) in en) {
                val o = other[k] ?: continue
                val budget = maxOf(v.length * 2, v.length + 14)
                assertTrue("$tag/$k is ${o.length} characters, English is ${v.length}, budget $budget: shorten it, or record the measurement in docs/I18N.md", o.length <= budget)
            }
        }
    }

    @Test fun everyLanguageKeepsTheSameLineCount() {
        val en = texts("en")
        for (tag in Languages.tags) {
            if (tag == "en") continue
            val other = texts(tag)
            for ((k, v) in en) {
                if (!v.contains('\n')) continue
                val o = other[k] ?: continue
                assertEquals("$tag/$k has a different number of lines (a setup step was dropped or merged)", v.count { it == '\n' }, o.count { it == '\n' })
            }
        }
    }

    @Test fun nothingIsLeftInEnglishByAccident() {
        val en = texts("en")
        for (tag in Languages.tags) {
            if (tag == "en") continue
            val other = texts(tag)
            val copied = en.filter { (k, v) -> k != "app_name" && !k.startsWith("language_") && v.length > 3 && hasWords(v) && other[k] == v }.keys
            assertEquals("$tag copies the English text (a missed translation): $copied", emptySet<String>(), copied)
        }
    }

    @Test fun theRuleItselfIsCalibrated() {
        // a budget of twice English would pass a paragraph; the test above is only meaningful if a longer text fails it
        val en = "Off"
        assertTrue("a short label has room for its translation", 8 <= maxOf(en.length * 2, en.length + 14))
        assertTrue("a translation twice as long as a 60-character note is caught", 121 > maxOf(60 * 2, 60 + 14))
    }
}
