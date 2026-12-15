package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The English texts use US spelling (the strings already do: "Private DNS", "Mixes", "Data Saver"). Pins the one British spelling that was in README.md. */
class DocEnSpellingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun readmeAndNotesUseUsSpelling() {
        val british = Regex("\\b(recognis\\w*|colour\\w*|behaviour\\w*|organis\\w*|normalis\\w*|initialis\\w*|summaris\\w*|cancelled|favour\\w*)\\b", RegexOption.IGNORE_CASE)
        for (p in listOf("docs/GUIDE.md", "docs/RELEASE_NOTES_1.0.md", "src/main/res/values/strings.xml"))
            assertTrue("$p: ${british.find(file(p))?.value}", !british.containsMatchIn(file(p)))
    }
}
