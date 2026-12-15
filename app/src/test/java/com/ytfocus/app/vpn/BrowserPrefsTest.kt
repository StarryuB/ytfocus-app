package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The picker writes the choice, the service reads it in onCreate before startForeground: same process, plain prefs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowserPrefsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx = org.robolectric.RuntimeEnvironment.getApplication()

    @Test fun neverWrittenReadsAsNeverChosen() {
        assertNull(BrowserPrefs.get(ctx))
    }

    @Test fun whatThePickerSavesIsWhatTheServiceReads() {
        BrowserPrefs.set(ctx, setOf("com.android.chrome", "org.mozilla.firefox"))
        assertEquals(setOf("com.android.chrome", "org.mozilla.firefox"), BrowserPrefs.get(ctx))
    }

    @Test fun theLastChoiceWins() {
        BrowserPrefs.set(ctx, setOf("com.android.chrome", "com.brave.browser"))
        BrowserPrefs.set(ctx, setOf("com.brave.browser"))
        assertEquals(setOf("com.brave.browser"), BrowserPrefs.get(ctx))
    }

    @Test fun aDamagedValueReadsAsNeverChosenInsteadOfThrowing() {
        ctx.getSharedPreferences("ytfocus_browsers", android.content.Context.MODE_PRIVATE).edit().putInt("enabled", 7).commit()
        assertNull("a String read over an Int is a ClassCastException without SafePrefs", BrowserPrefs.get(ctx))
    }
}
