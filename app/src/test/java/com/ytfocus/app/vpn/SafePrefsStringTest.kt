package com.ytfocus.app.vpn

import android.content.Context
import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** coverage-next-4: SafePrefs.string — a value of the wrong type reads as the default instead of throwing
    (the read runs on service and receiver paths where one odd value would crash every caller). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SafePrefsStringTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()
    private fun p(): SharedPreferences = ctx.getSharedPreferences("ytf_safeprefs_test", Context.MODE_PRIVATE)

    @Test fun string_wrongTypeReadsAsDefault() {
        p().edit().clear().putLong("k", 7L).commit()
        assertEquals("d", SafePrefs.string(p(), "k", "d"))
        p().edit().putString("k", "v").commit()
        assertEquals("v", SafePrefs.string(p(), "k", "d"))
    }

    @Test fun string_absentKeyReadsTheDefaultEvenNull() {
        p().edit().clear().commit()
        assertEquals("d", SafePrefs.string(p(), "absent", "d"))
        assertNull(SafePrefs.string(p(), "absent", null))
    }
}
