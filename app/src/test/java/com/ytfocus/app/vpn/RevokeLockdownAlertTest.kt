package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* A revoke while the recorded lockdown is still ours leaves the browser with no network and a disarmed watchdog (which alone posts the id 5 alert). */
class RevokeLockdownAlertTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val revoke: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }
            .readText().filterNot { it.isWhitespace() }.substringAfter("overridefunonRevoke(").substringBefore("overridefunonDestroy(")
    }

    /* RED on base: onRevoke posts only id 2. Product gap: the alert text says the filter stopped, not that the network is blocked. */
    @Test fun aRevokeUnderLockdownPostsTheNetworkBlockedAlertAfterTheDisarm() {
        val dis = revoke.indexOf("Watchdog.disarm(this)")
        val post = revoke.indexOf("StopAlert.showLockdownStuck(this)")
        assertTrue("a revoke reports every time and marks the episode", revoke.contains("WatchdogRestart.lockdownStuck({StopAlert.showLockdownStuck(this)},Watchdog.lockdownFlag(this),force=true)"))
        assertTrue("onRevoke must post id 5 when the recorded lockdown is on", post >= 0)
        assertTrue("after the disarm, which clears id 5", post > dis)
        val cond = revoke.substring(maxOf(0, post - 120), post)
        assertTrue("only when lockdown is recorded: $cond", cond.contains("AlwaysOn.status(this,packageName).lockdown"))
    }

    /* guards, pass on base */
    @Test fun theStoppedAlertStillComesFirstAndTheWatchdogStaysOff() {
        assertTrue(revoke.indexOf("notifyStoppedIfUnexpected(revoked=true)") in 0 until revoke.indexOf("super.onRevoke()"))
        assertFalse(revoke.contains("Watchdog.arm(") || revoke.contains("Watchdog.schedule("))
    }
}
