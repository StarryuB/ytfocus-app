package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/GLOSSARY.vi.md: every Vietnamese term in the table is written exactly as the file named in its "Nguồn" column writes it. No English twin, so DocParityTest does not read it. */
class ViGlossaryTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val rows get() = file("docs/GLOSSARY.vi.md").lines().filter { it.startsWith("| ") && !it.startsWith("| Tiếng Anh") }
        .map { r -> r.trim('|').split(" | ").map { it.trim() } }

    @Test fun everyTermIsInItsSource() {
        assertTrue(rows.size >= 30)
        for (r in rows) {
            assertTrue("row needs 4 columns: $r", r.size == 4 && r.all { it.isNotBlank() })
            val src = when (r[2]) { "strings.xml" -> file("src/main/res/values-vi/strings.xml"); else -> file(r[2].let { if (it.contains("/")) it else it }) }
            assertTrue("\"${r[1]}\" is not in ${r[2]}", src.contains(r[1]))
        }
    }

    @Test fun noDuplicateTermsAndNoBannedWords() {
        assertTrue(rows.map { it[0] }.toSet().size == rows.size && rows.map { it[1] }.toSet().size == rows.size)
        val t = file("docs/GLOSSARY.vi.md").replace(Regex("`[^`]*`"), "").replace("\"app\"", "").replace("| App |", "")
        assertTrue(!Regex("(?<!\\w)(lane|bấm)(?!\\w)").containsMatchIn(t.replace("không dùng \"bấm\" cho", "")))
    }

    @Test fun explanationsAreOneShortLine() { for (r in rows) assertTrue("too long: ${r[3]}", r[3].split(" ").size <= 28 && r[3].endsWith(".")) }
}
