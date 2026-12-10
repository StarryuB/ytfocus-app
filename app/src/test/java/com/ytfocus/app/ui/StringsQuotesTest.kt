package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** aapt drops unescaped double quotes but keeps spaces inside them, which made "Add  !word" (double space). */
class StringsQuotesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val files = listOf("values", "values-vi").map { File("src/main/res/$it/strings.xml") }

    private fun bodies(f: File) = Regex("<string[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        .findAll(f.readText()).map { it.groupValues[1] }.toList()

    @Test fun noUnescapedQuotes() {
        for (f in files) for (b in bodies(f)) assertTrue("${f.parent}: unescaped quote in: ${b.take(60)}", !Regex("(?<!\\\\)\"").containsMatchIn(b))
    }

    @Test fun noDoubleSpaces() {
        for (f in files) for (b in bodies(f)) assertTrue("${f.parent}: double space in: ${b.take(60)}", !b.contains("  "))
    }

    /** A line break can fall between "!" and "=" in the example, splitting "!=nba" across lines. */
    @Test fun syntaxHintExampleHasNoBangEqualsToken() {
        for (f in files) {
            val hint = bodies(f).first { it.contains("=game") }
            val example = hint.substringAfter("=game").substringBefore(".")
            assertTrue("${f.parent}: example after =game must not contain !=", !example.contains("!="))
        }
    }
}
