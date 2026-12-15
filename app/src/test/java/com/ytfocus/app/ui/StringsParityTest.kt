package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsParityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun load(dir: String): Map<String, String> {
        val f = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val re = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        return re.findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2] }
    }
    private val en = load("values")
    private val vi = load("values-vi")
    private fun placeholders(s: String) = Regex("%\\d*\\$?[sd]").findAll(s).map { it.value.replace(Regex("^%\\d+\\$"), "%") }.sorted().toList()

    @Test fun sameKeys() {
        assertEquals("missing in vi", emptySet<String>(), en.keys - vi.keys)
        assertEquals("extra in vi", emptySet<String>(), vi.keys - en.keys)
    }
    @Test fun samePlaceholders() {
        for ((k, v) in en) assertEquals("placeholders differ in $k", placeholders(v), placeholders(vi.getValue(k)))
    }
    @Test fun noEmptyValues() {
        for ((k, v) in vi) assertTrue("vi $k empty", v.isNotBlank())
        for ((k, v) in en) assertTrue("en $k empty", v.isNotBlank())
    }
    @Test fun sameLineBreaksInStepLists() {
        for (k in listOf("setup_cert_steps", "setup_cert_steps_14", "ca_steps_honor"))
            assertEquals(k, en.getValue(k).split("\\n").size, vi.getValue(k).split("\\n").size)
    }
    @Test fun viIsActuallyTranslated() {
        val same = en.filter { (k, v) -> vi[k] == v && k != "app_name" && v.any { it.isLetter() } }.keys
        // Allowed to match: brand/technical words only
        assertTrue("untranslated: $same", same.all { it in setOf("topic_counts") || it.startsWith("language_") } || same.isEmpty())
    }
}
