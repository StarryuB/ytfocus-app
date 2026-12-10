package com.ytfocus.app

import android.content.Context
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * lane/fuzz-cfg-r5. L10n with a damaged or odd stored language. SYNTHETIC, NOT run (gradle paused).
 * RED by reading: L10n.current uses SharedPreferences.getString, which throws ClassCastException when "lang" holds another type; it runs in
 * attachBaseContext, so the app would crash at every start. Any other string is passed on as a language tag.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class L10nFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun prefs() = ctx.getSharedPreferences("ytfocus_lang", Context.MODE_PRIVATE)

    @Test fun aLangValueOfAnotherTypeFallsBackToEnglish() {
        for (put in listOf<(android.content.SharedPreferences.Editor) -> Unit>(
            { it.putInt("lang", 5) }, { it.putBoolean("lang", true) }, { it.putLong("lang", 1L) }, { it.putFloat("lang", 1f) }, { it.putStringSet("lang", setOf("vi")) })) {
            prefs().edit().clear().also(put).commit()
            assertEquals("en", L10n.current(ctx))
            L10n.wrap(ctx)
        }
    }
    @Test fun anyStoredTagGivesEnglishOrVietnameseAndWrapNeverThrows() {
        for (tag in listOf("", " ", "und", "xx", "fr", "en-US", "EN", "../..", "\u0000", "vi-VN-x-lvariant", "zh-Hant-TW", "i-klingon", "a".repeat(10_000), "\uD800", "vi\n", "null")) {
            prefs().edit().clear().putString("lang", tag).commit()
            val cur = L10n.current(ctx)
            assertTrue("'${tag.take(20)}' gave '$cur'", cur == "en" || cur == "vi")
            val w = L10n.wrap(ctx)
            assertEquals(cur, w.resources.configuration.locales[0].language)
        }
    }
    @Test fun vietnameseStaysVietnamese_regression() {
        L10n.set(ctx, "vi")
        assertEquals("vi", L10n.current(ctx))
        assertEquals("vi", L10n.wrap(ctx).resources.configuration.locales[0].language)
        L10n.set(ctx, "en")
        assertEquals("en", L10n.current(ctx))
    }
    @Test fun setStoresOnlyASupportedLanguage() {
        for (bad in listOf("fr", "", "../x", "a".repeat(5000))) {
            L10n.set(ctx, bad)
            assertEquals("en", prefs().getString("lang", null))
        }
        L10n.set(ctx, "vi"); assertEquals("vi", prefs().getString("lang", null))
    }
    @Test fun noStoredValueIsEnglish_regression() {
        prefs().edit().clear().commit()
        assertEquals("en", L10n.current(ctx))
    }
}
