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

    /** docs/RELEASE_NOTES_1.0.md describes the build that shipped, not this tree: the published v1.0 asset has
     *  [RELEASE_1_0_TOGGLES] toggles (whitelistOn, the 30th field today, is not in its classes.dex - checked
     *  2026-12-17), so that file is held to the shipped count while every doc about the current code stays on the
     *  code's. Same split, same reason, as tools/doc-sim.py and tools/docs-numbers-test.js. */
    @Test fun docsSayTheRealCount() {
        val n = fields.size
        for ((p, want) in listOf("docs/GUIDE.md" to n, "docs/RELEASE_NOTES_1.0.md" to RELEASE_1_0_TOGGLES))
            for (m in Regex("""(\d+) (toggles|switches)""").findAll(file(p)))
                assertEquals("$p: ${m.value} (real $want${if (want != n) ", the published v1.0 asset" else ""})", want, m.groupValues[1].toInt())
    }

    @Test fun readmeSaysHowManyAreOnByDefault() {
        assertTrue("$defaultOn on by default", file("docs/GUIDE.md").contains("${fields.size} toggles, $defaultOn on by default"))
    }

    @Test fun eachReadmeHeadingAppearsOnce() {
        for (p in listOf("docs/GUIDE.md")) {
            val h = file(p).lines().filter { it.startsWith("## ") }
            assertEquals("$p repeats a heading: $h", h.toSet().size, h.size)
        }
    }

    @Test fun readmeCarriesTheCromiteHintAsTheAppShowsIt() {
        fun hint(d: String) = Regex("""name="cert_cromite_hint">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(strings(d))!!.groupValues[1].replace("\\\"", "\"")
        assertTrue(file("docs/GUIDE.md").contains(hint("values")))
    }

    private companion object {
        /** What the published ytfocus-1.0-vc78.apk ships: Config.TOGGLE_FIELDS minus whitelistOn, which is not in its dex. */
        const val RELEASE_1_0_TOGGLES = 29
    }
}
