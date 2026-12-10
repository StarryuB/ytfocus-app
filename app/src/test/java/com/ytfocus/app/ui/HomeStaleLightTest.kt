package com.ytfocus.app.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** coverage-next-5 (ui part, Robolectric): HomeAttention.clearStaleStartErrorIfBrowserBack and
    HomeReads.lightRead (private -> internal, visibility only). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeStaleLightTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ctx: Context get() = RuntimeEnvironment.getApplication()

    private fun installUsableChrome() {
        val apk = java.io.File.createTempFile("chrome", ".apk")
        apk.deleteOnExit()
        val pi = PackageInfo()
        pi.packageName = "com.android.chrome"
        pi.applicationInfo = ApplicationInfo().apply {
            packageName = "com.android.chrome"
            enabled = true
            sourceDir = apk.absolutePath
        }
        shadowOf(ctx.packageManager).installPackage(pi)
    }

    @Test fun clearStale_browserMissingGoesOnceABrowserIsUsable() {
        installUsableChrome()
        com.ytfocus.app.vpn.YtVpnService.lastError.value = com.ytfocus.app.R.string.browser_missing
        try {
            clearStaleStartErrorIfBrowserBack(ctx)
            assertNull(com.ytfocus.app.vpn.YtVpnService.lastError.value)
        } finally {
            com.ytfocus.app.vpn.YtVpnService.lastError.value = null
        }
    }

    @Test fun clearStale_keptWithoutABrowserAndOtherErrorsKept() {
        com.ytfocus.app.vpn.YtVpnService.lastError.value = com.ytfocus.app.R.string.browser_missing
        try {
            clearStaleStartErrorIfBrowserBack(ctx)
            assertEquals(com.ytfocus.app.R.string.browser_missing, com.ytfocus.app.vpn.YtVpnService.lastError.value)
        } finally {
            com.ytfocus.app.vpn.YtVpnService.lastError.value = null
        }
        installUsableChrome()
        com.ytfocus.app.vpn.YtVpnService.lastError.value = com.ytfocus.app.R.string.vpn_failed
        try {
            clearStaleStartErrorIfBrowserBack(ctx)
            assertEquals(com.ytfocus.app.R.string.vpn_failed, com.ytfocus.app.vpn.YtVpnService.lastError.value)
        } finally {
            com.ytfocus.app.vpn.YtVpnService.lastError.value = null
        }
    }

    @Test fun lightRead_pullsTheWatchdogPrefs() {
        ctx.getSharedPreferences("ytf_watchdog", Context.MODE_PRIVATE).edit().clear().putBoolean("armed", true).putInt("down", 3).commit()
        val l = HomeReads.lightRead(ctx, false)
        assertTrue(l.armed)
        assertEquals(3, l.down)
        assertTrue(l.notifOn) // nothing denied on a fresh device
        assertFalse(l.alwaysOn.enabled) // never recorded
    }
}
