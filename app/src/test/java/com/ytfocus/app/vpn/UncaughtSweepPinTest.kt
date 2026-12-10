package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** System calls that can throw and were not caught: the consent dialog launchers (no such activity on some devices), the notification permission launcher, VpnService.prepare, and the notification refresh in onStartCommand.
 *  An uncaught exception ends the process, and the VPN service lives in it. tools/uncaught-sweep-test.js has the same rules by line; docs/UNCAUGHT_SWEEP.md the table. Source pins, NOT COMPILED, NOT RUN. */
class UncaughtSweepPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(vararg rel: String): String = rel.map { r -> listOf(File("src/main/java/com/ytfocus/app/$r"), File("app/src/main/java/com/ytfocus/app/$r")).first { it.isFile }.readText().filterNot { it.isWhitespace() } }.single()

    @Test fun homeGuardsTheConsentLauncherAndPrepare() {
        val h = flat("ui/HomeScreen.kt")
        assertTrue(h.contains("UiStart.call({vpnPerm.launch(prep)}"))
        assertTrue(h.contains("runCatching{VpnService.prepare(ctx)}.getOrNull()"))
    }
    @Test fun setupGuardsTheConsentLauncherPrepareAndTheNotificationLauncher() {
        val s = flat("ui/SetupScreen.kt")
        assertTrue(s.contains("UiStart.call({vpnLauncher.launch(prep)},{vpnFailed=true})"))
        assertTrue(s.contains("runCatching{VpnService.prepare(ctx)}.getOrNull()"))
        assertTrue(s.contains("runCatching{askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)}"))
        assertEquals("the dialog is still only opened from one place", 1, Regex(Regex.escape("vpnLauncher.launch(")).findAll(s).count())
    }
    @Test fun mainActivityGuardsTheNotificationLauncher() { assertTrue(flat("MainActivity.kt").contains("runCatching{askNotif.launch(Manifest.permission.POST_NOTIFICATIONS)}")) }
    @Test fun theNotificationRefreshInOnStartCommandIsGuarded() { assertTrue(flat("vpn/YtVpnService.kt").contains("runCatching{nm.notify(1,buildRunningNotification(nm))}")) }
}
