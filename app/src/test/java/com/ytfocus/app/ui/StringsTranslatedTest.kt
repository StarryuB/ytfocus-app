package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Guards that values-vi is actually Vietnamese, not a copy of the English text. */
class StringsTranslatedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun loadStrings(dir: String): Map<String, String> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
    private fun loadPlurals(dir: String): Map<String, Set<String>> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val re = Regex("<plurals name=\"([^\"]+)\"[^>]*>(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(f.readText()).associate { m ->
            m.groupValues[1] to Regex("quantity=\"([^\"]+)\"").findAll(m.groupValues[2]).map { it.groupValues[1] }.toSet()
        }
    }
    private val en = loadStrings("values")
    private val vi = loadStrings("values-vi")
    /** Brand, language names and the punctuation-only joiner topic_counts stay identical on purpose. */
    private val sameAsEnglish = setOf("app_name", "language_en", "language_vi", "language_es", "topic_counts")

    @Test fun everyStringIsTranslated() {
        for ((k, v) in en) {
            if (k in sameAsEnglish) continue
            assertNotEquals("vi $k is untranslated (same as en)", v.trim(), vi.getValue(k).trim())
        }
    }
    @Test fun pluralsHaveSameQuantities() {
        val e = loadPlurals("values"); val v = loadPlurals("values-vi")
        assertEquals("plurals keys differ", e.keys, v.keys)
        /* vi has one plural form: "other" only; en may add "one". vi must not have a form en lacks. */
        for ((k, qs) in e) assertTrue("vi plurals in $k must be a subset of en with 'other'", v.getValue(k).all { it in qs } && "other" in v.getValue(k))
    }
}
