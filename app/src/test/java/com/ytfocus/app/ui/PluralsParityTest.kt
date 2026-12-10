package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** StringsParityTest covers <string>; this covers <plurals>: same names, and every item of a VI plural carries the placeholders its EN plural has (the "one" item may drop %d when the number is spelled out, so the check is on the set per plural). */
class PluralsParityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun load(dir: String): Map<String, Map<String, String>> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val block = Regex("<plurals name=\"([^\"]+)\">(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL)
        val item = Regex("<item quantity=\"(\\w+)\">(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
        return block.findAll(f.readText()).associate { b -> b.groupValues[1] to item.findAll(b.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] } }
    }
    private val en = load("values")
    private val vi = load("values-vi")
    private fun ph(s: String) = Regex("%\\d*\\$?[sd]").findAll(s).map { it.value.replace(Regex("^%\\d+\\$"), "%") }.sorted().toList()

    @Test fun sameNames() {
        assertTrue("there are plurals", en.isNotEmpty())
        assertEquals("missing in vi", emptySet<String>(), en.keys - vi.keys)
        assertEquals("extra in vi", emptySet<String>(), vi.keys - en.keys)
    }
    @Test fun samePlaceholderSets() {
        for ((k, items) in en) assertEquals("placeholders differ in plural $k", items.values.map { ph(it) }.toSet(), vi.getValue(k).values.map { ph(it) }.toSet())
    }
    @Test fun viHasTheOtherItemAndNoEmptyItem() {
        for ((k, items) in vi) {
            assertTrue("vi plural $k has no \"other\" item", "other" in items)
            for ((q, v) in items) assertTrue("vi $k/$q empty", v.isNotBlank())
        }
    }
}
