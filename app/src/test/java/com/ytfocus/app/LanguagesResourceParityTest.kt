package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Every registered language ships a complete resource file. This is the test that answers "is the third language
 * done?": a values-<tag>/strings.xml missing a key, or a values-* folder nobody registered, is red here.
 * English lives in res/values/. Source files only, no Android runtime.
 */
class LanguagesResourceParityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun rel(tag: String) = if (tag == "en") "src/main/res/values/strings.xml" else "src/main/res/values-$tag/strings.xml"
    private fun file(tag: String) = listOf(File(rel(tag)), File("app/${rel(tag)}")).first { it.isFile }

    /** Base names, so a plural counts once: Vietnamese has no "one" form and is not short because of it. */
    private fun keys(tag: String): Set<String> =
        Regex("<(?:string|plurals)\\s+name=\"([^\"]+)\"").findAll(file(tag).readText()).map { it.groupValues[1] }.toSet()

    @Test fun everyRegisteredLanguageHasTheSameKeysAsEnglish() {
        val en = keys("en")
        assertTrue("English has strings", en.size > 100)
        for (tag in Languages.tags) {
            val other = keys(tag)
            assertEquals("values-$tag/strings.xml is missing these keys", emptySet<String>(), en - other)
            assertEquals("values-$tag/strings.xml has keys English does not (dead in every other language)", emptySet<String>(), other - en)
        }
    }

    @Test fun everyLanguageIsNamedInEveryLanguage() {
        for (tag in Languages.tags) {
            val k = keys(tag)
            for (named in Languages.tags) assertTrue("values-$tag/strings.xml has no language_$named", k.contains("language_$named"))
        }
    }

    @Test fun noStringsFolderIsMissingFromTheLanguageList() {
        val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        val folders = res.listFiles().orEmpty()
            .filter { it.isDirectory && File(it, "strings.xml").isFile }
            .map { if (it.name == "values") "en" else it.name.removePrefix("values-") }
            .toSet()
        assertEquals("a res/values-*/strings.xml folder is not in Languages.all (or the other way round)", Languages.tags.toSet(), folders)
    }
}
