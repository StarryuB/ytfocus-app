package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* A service that crashes while running (a dead tun or proxy thread) restarts after the fixed RESTART_MS (3 s) every time, because CrashRestart ignores the down counter: the watchdog's 1, 2, 4, 8, 10 minute back-off only governs a start that fails or an alarm that finds the service down. A cause that repeats (a proxy that cannot bind, a tun that dies at once) therefore restarts about every 5 to 10 seconds, for ever, with an id 2 alert each time (a start clears the previous one, so setOnlyAlertOnce does not help). The crash restart now takes the down counter and the lockdown flag and uses the same back-off after the first crash. Source pins; the model test is in the GREEN commit. */
class CrashRestartPinTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val gate: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/RebuildGate.kt") }
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val wd: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }

    @Test fun crashRestartTakesTheDownCounterAndLockdown() {
        val b = SrcPin.between(gate, "objectCrashRestart{", "objectBrowserSet{")
        assertTrue(b.contains("fundelayMs(armed:Boolean,wasRunning:Boolean,userStopped:Boolean,consecutiveDown:Int=0,lockdown:Boolean=false):Long?"))
        assertTrue("after the first crash it uses the watchdog back-off", b.contains("WatchdogBackoff.delayMs(consecutiveDown,lockdown)"))
        assertTrue("never faster than the fixed restart", b.contains("maxOf(RebuildGate.RESTART_MS,"))
    }

    @Test fun bothCrashPathsPassTheCounter() {
        val call = "CrashRestart.delayMs(Watchdog.isArmed(this),isRunning.value,stopRequested,Watchdog.downCount(this),"
        assertEquals("recoverAfterCrash and onDestroy", 2, SrcPin.count(svc, call))
    }

    @Test fun watchdogExposesTheCounter() {
        assertTrue(wd.contains("fundownCount(ctx:Context):Int"))
    }
}
