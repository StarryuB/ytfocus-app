package com.ytfocus.app.ui

import com.ytfocus.app.R
import com.ytfocus.app.vpn.AlwaysOn
import com.ytfocus.app.vpn.LockdownEscape
import com.ytfocus.app.vpn.LockdownNote
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** UX review: the lockdown line must not vanish while the network is still blocked. */
class LockdownUxTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val home get() = File(ui, "HomeScreen.kt").readText()

    @Test fun noteShowsWhenArmedButRestartsKeepFailing() {
        assertTrue(LockdownNote.show(true, running = false, watchdogArmed = true, consecutiveDown = LockdownEscape.AFTER))
        assertTrue(LockdownNote.show(true, running = false, watchdogArmed = true, consecutiveDown = LockdownEscape.AFTER + 5))
        assertFalse("still retrying", LockdownNote.show(true, running = false, watchdogArmed = true, consecutiveDown = LockdownEscape.AFTER - 1))
        assertTrue(LockdownNote.show(true, running = false, watchdogArmed = false, consecutiveDown = 0))
        assertFalse(LockdownNote.show(true, running = true, watchdogArmed = true, consecutiveDown = 9))
        assertFalse(LockdownNote.show(false, running = false, watchdogArmed = true, consecutiveDown = 9))
    }

    @Test fun lockdownDoesNotExpireWhileStopped() {
        assertEquals(AlwaysOn.Status(false, true), AlwaysOn.applyFreshness(AlwaysOn.Status(true, true), fresh = false))
        assertEquals(AlwaysOn.Status(false, true), AlwaysOn.applyFreshness(AlwaysOn.Status(false, true), fresh = false))
        assertEquals(AlwaysOn.Status(false, false), AlwaysOn.applyFreshness(AlwaysOn.Status(true, false), fresh = false))
        assertEquals(AlwaysOn.Status(true, true), AlwaysOn.applyFreshness(AlwaysOn.Status(true, true), fresh = true))
    }

    @Test fun statusPageUsesTheSameRunningAsHome() {
        val status = home.substringAfter("fun StatusPage(")
        assertFalse("StatusPage reads lockdown without running", Regex("""AlwaysOn\.status\(ctx, ctx\.packageName\)""").containsMatchIn(home))
        assertTrue("both pages read through HomeReads with their running value", Regex("""HomeReads\.read\(ctx, (running|YtVpnService\.isRunning\.value), g\)""").findAll(home).count() >= 2 && status.contains("HomeReads.read(ctx, running, g)"))
        assertTrue(File(ui, "HomeReads.kt").readText().contains("AlwaysOn.status(ctx, ctx.packageName, running)"))
    }

    @Test fun vpnSettingsFallsBackToSettings() {
        val calls = mutableListOf<String>()
        assertTrue(openVpnSettings { calls += it })
        assertEquals(listOf("android.settings.VPN_SETTINGS"), calls)
        calls.clear()
        assertTrue(openVpnSettings { calls += it; if (it == "android.settings.VPN_SETTINGS") throw android.content.ActivityNotFoundException() })
        assertEquals(listOf("android.settings.VPN_SETTINGS", "android.settings.SETTINGS"), calls)
        assertFalse(openVpnSettings { throw android.content.ActivityNotFoundException() })
        assertFalse(openVpnSettings { throw SecurityException() })
    }

    @Test fun noBareStartActivityForVpnSettings() {
        assertFalse(home.contains("startActivity(Intent(\"android.settings.VPN_SETTINGS\"))"))
        assertTrue(Regex("""openVpnSettings\s*\{""").findAll(home).count() >= 3)
    }

    @Test fun browserMissingWhileNetworkIsBlockedOpensVpnSettings() {
        assertEquals(ErrorAction.OPEN_VPN_SETTINGS, errorAction(R.string.browser_missing, lockdownOff = true))
        assertEquals(ErrorAction.GET_BROWSER, errorAction(R.string.browser_missing, lockdownOff = false))
        assertEquals(ErrorAction.GET_BROWSER, errorAction(R.string.browser_missing))
        assertEquals(ErrorAction.RETRY, errorAction(R.string.vpn_failed, lockdownOff = true))
        assertEquals(ErrorAction.OPEN_CERT, errorAction(R.string.ca_failed, lockdownOff = true))
        assertEquals(ErrorAction.NONE, errorAction(null, lockdownOff = true))
        assertTrue("Home passes lockdownOff", home.contains("errorAction(startError, lockdownOff)"))
    }

    @Test fun armedIsReadWhenComposedNotOnlyOnResume() {
        assertFalse(home.contains("var armed by remember { mutableStateOf(false) }"))
        assertFalse(home.contains("mutableStateOf(com.ytfocus.app.vpn.Watchdog.isArmed(ctx))"))   /* HomeReads moved the prefs read off Main */
        assertTrue(Regex("""var armed by remember \{ mutableStateOf\(HomeReads\.last\.armed\) \}""").findAll(home).count() >= 2)   /* Home and Status start from the last read */
    }

    @Test fun homeAndStatusPassConsecutiveDown() {
        assertTrue(Regex("""LockdownNote\.show\([^\n]*consecutiveDown|LockdownNote\.show\([^\n]*\bdown\b""").findAll(home).count() >= 2)
    }
}
