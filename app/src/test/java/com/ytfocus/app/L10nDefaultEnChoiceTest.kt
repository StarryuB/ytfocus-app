package com.ytfocus.app

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The two halves of the owner's language request (2026-11-30 18:54): the UI starts in English even on a Vietnamese device,
 * and the Vietnamese choice in Settings wins and is still there the next time the app opens.
 * Robolectric: the device locale is vi-VN for the whole class.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "vi-rVN")
class L10nDefaultEnChoiceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun prefs() = ctx.getSharedPreferences("ytfocus_lang", Context.MODE_PRIVATE)

    @Test fun aVietnameseDeviceWithNothingChosenReadsEnglish() {
        prefs().edit().clear().commit()
        assertEquals("en", L10n.current(ctx))
    }

    @Test fun choosingVietnameseWinsAndSurvivesTheNextOpen() {
        prefs().edit().clear().commit()
        L10n.set(ctx, "vi")
        assertEquals("vi", L10n.current(ctx))
        assertEquals("vi", prefs().getString("lang", null))
        /* the next open reads the stored value, not the device default */
        assertEquals("vi", L10n.current(RuntimeEnvironment.getApplication()))
    }
}
