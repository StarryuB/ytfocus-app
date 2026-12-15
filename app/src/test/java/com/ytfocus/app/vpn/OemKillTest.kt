package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OemKillTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun armedAndNotRunningRearmsLikeBoot() = assertEquals(bootRestartDelayMs(true), rearmDelayMs(true, false))
    @Test fun runningNeedsNoRearm() = assertNull(rearmDelayMs(true, true))
    @Test fun notArmedNeedsNoRearm() = assertNull(rearmDelayMs(false, false))
    @Test fun appLaunchRearmsAfterAForceStop() {
        val s = File("src/main/java/com/ytfocus/app/MainActivity.kt").readText().replace(Regex("\\s+"), "")
        assertTrue(s.contains("rearmDelayMs(Watchdog.wantsOn(this),YtVpnService.isRunning.value)"))
        assertTrue(s.contains("Watchdog.schedule(this,"))
    }
}
