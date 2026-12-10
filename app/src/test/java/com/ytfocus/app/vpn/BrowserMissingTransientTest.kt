package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BrowserMissingTransientTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/" + p) }.first { it.exists() }.readText().replace(Regex("\\s+"), "")
    @Test fun userStartDisarmsAtOnce() = assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 0))
    @Test fun firstWatchdogMissDoesNotDisarm() = assertFalse(StartGate.disarmsOnMissingBrowser(fromWatchdog = true, missingInARow = 1))
    @Test fun secondWatchdogMissInARowDisarms() = assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = true, missingInARow = 2))
    @Test fun serviceUsesTheCounterAndArmResetsIt() {
        val s = flat("YtVpnService.kt")
        assertTrue(s.contains("valnoBrowserN=if(fromWatchdog||fromBoot||startedBySystem)Watchdog.bumpNoBrowser(this)else0"))
        assertTrue(s.contains("StartGate.disarmsOnMissingBrowser(fromWatchdog,noBrowserN,fromBoot,startedBySystem)"))
        assertTrue(flat("Watchdog.kt").contains(".putInt(NOBROWSER,0).commit()schedule(ctx)"))
    }
}
