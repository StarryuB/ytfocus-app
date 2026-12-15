package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The switch count in the docs is the real one: Config.TOGGLE_FIELDS, the t_* strings, and the defaults in FilterConfig.kt. */
class DocTogglesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val cfg = file("src/main/java/com/ytfocus/app/inject/FilterConfig.kt")
    private val fields: List<String> = Regex("""TOGGLE_FIELDS = listOf\((.*?)\)""", RegexOption.DOT_MATCHES_ALL).find(cfg)!!
        .groupValues[1].let { Regex(""""(\w+)"""").findAll(it).map { m -> m.groupValues[1] }.toList() }
    private val defaultOn = fields.count { Regex("""val $it: Boolean = true""").containsMatchIn(cfg) }
    private fun strings(d: String) = file("src/main/res/$d/strings.xml")

    @Test fun toggleStringsAreTheFieldsPlusTwoNotes() {
        for (d in listOf("values", "values-vi")) {
            val keys = Regex("""name="(t_\w+)"""").findAll(strings(d)).map { it.groupValues[1] }.toSet() - setOf("t_redirectNote", "t_ignored_reason")
            assertEquals(d, fields.map { "t_$it" }.toSet(), keys)
        }
        assertEquals("no duplicates", fields.size, fields.toSet().size)
    }

    @Test fun docsSayTheRealCount() {
        val n = fields.size
        for (p in listOf("docs/GUIDE.md", "docs/RELEASE_NOTES_1.0.md")) for (m in Regex("""(\d+) (toggles|switches)""").findAll(file(p))) assertEquals("$p: ${m.value}", n, m.groupValues[1].toInt())
        for (p in listOf("docs/GUIDE.vi.md", "docs/RELEASE_NOTES_1.0.vi.md")) for (m in Regex("""(\d+) công tắc""").findAll(file(p))) assertEquals("$p: ${m.value}", n, m.groupValues[1].toInt())
    }

    @Test fun readmeSaysHowManyAreOnByDefault() {
        assertTrue("$defaultOn on by default", file("docs/GUIDE.md").contains("${fields.size} toggles, $defaultOn on by default"))
        assertTrue("$defaultOn bật sẵn", file("docs/GUIDE.vi.md").contains("${fields.size} công tắc, $defaultOn bật sẵn"))
    }

    @Test fun eachReadmeHeadingAppearsOnce() {
        for (p in listOf("docs/GUIDE.md", "docs/GUIDE.vi.md")) {
            val h = file(p).lines().filter { it.startsWith("## ") }
            assertEquals("$p repeats a heading: $h", h.toSet().size, h.size)
        }
    }

    @Test fun readmeCarriesTheCromiteHintAsTheAppShowsIt() {
        fun hint(d: String) = Regex("""name="cert_cromite_hint">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(strings(d))!!.groupValues[1].replace("\\\"", "\"")
        assertTrue(file("docs/GUIDE.md").contains(hint("values")))
        assertTrue(file("docs/GUIDE.vi.md").contains(hint("values-vi")))
    }
}
