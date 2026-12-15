package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

/**
 * L10n.defaultFor: with nothing chosen yet the app language is English, whatever the device language is
 * (the owner, 2026-11-30 18:54 asked for an English UI). It used to follow the device: a Vietnamese device read "vi".
 * The choice in Settings still wins: L10nDefaultEnChoiceTest covers set / current / persisted value.
 * Plain JVM (java.util.Locale only).
 */
class L10nDefaultTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* the negative case the old rule got wrong: a Vietnamese device must still start in English */
    @Test fun aVietnameseDeviceStartsInEnglish() {
        assertEquals("en", L10n.defaultFor(Locale("vi")))
        assertEquals("en", L10n.defaultFor(Locale("vi", "VN")))
    }

    @Test fun anEnglishDeviceStartsInEnglish() {
        assertEquals("en", L10n.defaultFor(Locale.ENGLISH))
    }

    @Test fun anyOtherLanguageStartsInEnglish() {
        assertEquals("en", L10n.defaultFor(Locale.FRENCH))
        assertEquals("en", L10n.defaultFor(Locale.JAPANESE))
    }

    @Test fun aMissingLocaleStartsInEnglish() {
        assertEquals("en", L10n.defaultFor(null))
    }
}
