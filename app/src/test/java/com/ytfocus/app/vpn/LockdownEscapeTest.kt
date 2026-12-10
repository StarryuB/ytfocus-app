package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockdownEscapeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = File("src/main/java/com/ytfocus/app/vpn/$p").readText().replace(Regex("\\s+"), "")
    private fun res(v: String) = File("src/main/res/$v/strings.xml").readText()

    @Test fun thirdFailedRestartUnderLockdownAlerts() = assertTrue(LockdownEscape.shouldAlert(true, 3))
    @Test fun keepsAlertingWhileItKeepsFailing() = assertTrue(LockdownEscape.shouldAlert(true, 9))
    @Test fun twoFailuresAreStillTransient() = assertFalse(LockdownEscape.shouldAlert(true, 2))
    @Test fun noLockdownNoEscapeAlert() = assertFalse(LockdownEscape.shouldAlert(false, 9))

    @Test fun watchdogWiresTheAlertAndClearsIt() {
        val w = flat("Watchdog.kt")
        assertTrue(w.contains("LockdownEscape.shouldAlert(lockdown,down)"))
        /* the tick posts the notice once per down episode (WatchdogRestart.lockdownStuck with the stored flag); a running tick and a Stop end the episode */
        assertTrue(w.contains("WatchdogRestart.lockdownStuck({StopAlert.showLockdownStuck(ctx)},Watchdog.lockdownFlag(ctx))"))
        assertTrue(w.contains("Watchdog.lockdownFlag(ctx).shown=false"))
        assertTrue(w.contains("putBoolean(IPV6_ALERTED,false).putBoolean(LOCKDOWN_ALERTED,false).commit()"))
        assertTrue(w.split("StopAlert.clearLockdownStuck(ctx)").size - 1 == 2)   // running tick and disarm
    }
    @Test fun alertOpensVpnSettings() = assertTrue(flat("WatchdogRestart.kt").contains("Settings.ACTION_VPN_SETTINGS"))
    @Test fun textsExistInBothLanguages() {
        for (v in listOf("values", "values-vi")) for (k in listOf("alert_lockdown_title", "alert_lockdown_text"))
            assertTrue("$v/$k", res(v).contains("name=\"$k\""))
    }
}
