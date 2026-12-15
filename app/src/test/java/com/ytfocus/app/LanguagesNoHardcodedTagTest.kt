package com.ytfocus.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A language is named in Languages.kt and in strings.xml, nowhere else. This scan is what stops a third language
 * being half added: a screen that compares the stored choice to a literal tag, or reaches for language_en /
 * language_vi by name, would show the new language in one place and not the other.
 * Comments are dropped first (SrcPin.strip), so prose that mentions a tag is not a finding. Source scan.
 */
class LanguagesNoHardcodedTagTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val dir = listOf(File("src/main/java/com/ytfocus/app"), File("app/src/main/java/com/ytfocus/app")).first { it.isDirectory }
    private fun code(name: String) = SrcPin.strip(File(dir, name).readText())

    @Test fun l10nDoesNotNameALanguage() {
        val src = code("L10n.kt")
        for (tag in Languages.tags) assertFalse("L10n.kt names '$tag' itself; it must go through Languages", src.contains("\"$tag\""))
        assertTrue("L10n.supported reads the list", src.contains("Languages.byTag"))
        assertTrue("L10n.defaultFor reads the fallback", src.contains("Languages.fallback"))
    }

    @Test fun screensDoNotPickLanguagesByName() {
        for (name in listOf("ui/SettingsScreen.kt", "ui/HomeScreen.kt")) {
            val src = code(name)
            assertFalse("$name reaches for a language name resource directly", src.contains("language_en") || src.contains("language_vi"))
            for (tag in Languages.tags) assertFalse("$name compares the stored choice to \"$tag\"", Regex("==\\s*\"$tag\"").containsMatchIn(src))
        }
    }

    @Test fun theSettingsPickerBuildsItsRowsFromTheList() {
        val src = code("ui/SettingsScreen.kt")
        assertTrue("Settings lists Languages.all", src.contains("Languages.all"))
        assertTrue("Settings names each row from the entry", src.contains("lang.labelRes"))
    }

    @Test fun theHomeRowNamesTheCurrentLanguageFromTheList() {
        val src = code("ui/HomeScreen.kt")
        assertTrue("Home names the language from the list", src.contains("Languages.labelRes"))
    }

    @Test fun aCountIsFormattedInTheAppLanguage() {
        // "$count" is ASCII digits with no grouping in every language; Numbers.count formats it for the language
        val src = code("ui/HomeScreen.kt")
        assertTrue("Home formats its counts with Numbers.count", src.contains("Numbers.count(langTag"))
        assertFalse("Home still interpolates a raw count", Regex("\\$\\{(rawKw\\.size|topics\\.count|on)\\}").containsMatchIn(src))
    }
}
