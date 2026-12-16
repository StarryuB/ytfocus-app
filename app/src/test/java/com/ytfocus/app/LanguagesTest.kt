package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The language list is the one place a language is named: L10n reads it for the stored choice, the Settings picker
 * builds one row per entry, the Home row shows the current entry's name. Adding a language is one entry in
 * Languages.all plus values-<tag>/strings.xml; LanguagesResourceParityTest fails until that file is complete.
 * Plain JVM (no Android runtime).
 */
class LanguagesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun englishIsTheFallbackAndComesFirst() {
        assertEquals("en", Languages.fallback.tag)
        assertEquals("en", Languages.all.first().tag)
        assertEquals(Languages.fallback, Languages.all.first())
    }

    @Test fun everyTagIsAStoredChoiceThatSurvives() {
        for (tag in Languages.tags) {
            assertEquals(tag, Languages.byTag(tag).tag)
            assertEquals(tag, L10n.supported(tag))
        }
    }

    @Test fun anythingUnknownReadsAsTheFallback() {
        assertEquals("en", Languages.byTag(null).tag)
        assertEquals("en", Languages.byTag("").tag)
        assertEquals("en", Languages.byTag("fr").tag)
        assertEquals("en", Languages.byTag("VI").tag)
        assertEquals("en", Languages.byTag("vi-VN").tag)
        assertEquals("en", L10n.supported("fr"))
        assertEquals("en", L10n.defaultFor(null))
    }

    @Test fun tagsAreUniqueAndNameAValuesFolder() {
        assertEquals(Languages.tags.size, Languages.tags.toSet().size)
        for (tag in Languages.tags) assertTrue("tag '$tag' names res/values-$tag", Regex("[a-z]{2,3}").matches(tag))
    }

    @Test fun everyLanguageHasItsOwnNameResource() {
        assertEquals(Languages.tags.size, Languages.all.map { it.labelRes }.toSet().size)
        assertEquals(Languages.fallback.labelRes, Languages.labelRes(null))
        assertEquals(Languages.fallback.labelRes, Languages.labelRes("fr"))
        for (tag in Languages.tags) assertEquals(Languages.byTag(tag).labelRes, Languages.labelRes(tag))
    }
}
