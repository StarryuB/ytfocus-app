package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A count is written the way the app language writes it: grouping separator and digits follow the locale, not
 * Int.toString(). Only a count built in Kotlin needs this; a %d inside a string resource is already formatted by
 * the resource's own locale. Plain JVM.
 */
class NumbersLocaleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* The exact separator is the JDK's CLDR data (English ",", Vietnamese "."), not the app's choice: what the app
       owes is that the language's own formatter is used. So: grouping happened, and two languages do not format alike. */
    @Test fun englishGroupsAThousand() {
        val s = Numbers.count("en", 1234)
        assertEquals("four digits and one separator: $s", 5, s.length)
        assertEquals("four digits: $s", 4, s.count { Character.isDigit(it) })
    }

    @Test fun vietnameseGroupsAThousandAndDiffersFromEnglish() {
        val vi = Numbers.count("vi", 1234)
        assertEquals("four digits and one separator: $vi", 5, vi.length)
        assertEquals("four digits: $vi", 4, vi.count { Character.isDigit(it) })
        assertTrue("Vietnamese and English format 1234 the same ($vi): the language did not reach the formatter", vi != Numbers.count("en", 1234))
    }

    @Test fun aCountUnderAThousandHasNoSeparator() {
        for (tag in Languages.tags) assertEquals("count 42 in $tag", 2, Numbers.count(tag, 42).length)
    }

    @Test fun groupingNeverChangesTheNumberOfDigits() {
        for (tag in Languages.tags) {
            val digits = Numbers.count(tag, 1234567).count { Character.isDigit(it) }
            assertEquals("count 1234567 in $tag keeps seven digits", 7, digits)
        }
    }

    @Test fun anUnknownLanguageFormatsLikeTheFallback() {
        assertEquals(Numbers.count("en", 1234), Numbers.count(null, 1234))
        assertEquals(Numbers.count("en", 1234), Numbers.count("fr", 1234))
    }
}
