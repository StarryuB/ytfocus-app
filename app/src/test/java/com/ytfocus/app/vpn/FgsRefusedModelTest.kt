package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* lane/foreground-start-model. startForeground refused inside the service (Android 12+ background start limits, FGS type refused on 34+),
   for every start origin x armed x lockdown. A refusal must leave the user told (alert, or the Home error for a start the user made)
   or a retry coming (the alarm receiver's tick for a watchdog start, failStart's retry for boot and system starts). Not compiled, not run. */
class FgsRefusedModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private enum class Origin { USER, BOOT, SYSTEM, STICKY, WATCHDOG }
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }

    @Test fun everyRefusedForegroundStartIsTold_orRetried_orShownOnHome() {
        val silent = ArrayList<String>()
        for (o in Origin.values()) for (armed in listOf(true, false)) for (lockdown in listOf(true, false)) {
            val fromWd = o == Origin.WATCHDOG; val fromBoot = o == Origin.BOOT; val sys = o == Origin.SYSTEM || o == Origin.STICKY
            // the service refuses a watchdog start while disarmed before it gets to startForeground (StartGate.watchdogStartAllowed)
            if (fromWd && !armed) continue
            // the boot receiver does not start anything while disarmed
            if (fromBoot && !armed) continue
            // a null-intent start while disarmed is refused by StartGate.stickyStartAllowed and takes the ignored-start path: nothing was going to start
            if (o == Origin.STICKY && !armed) continue
            val alert = StartFailPolicy.fgsRefusedAlert(armed, sys) || StartFailPolicy.lockdownAlert(lockdown, fromWd, armed, fromBoot, sys)
            val retry = fromWd || StartFailPolicy.retryDelayMs(armed, fromWd, fromBoot, false, false, sys) != null
            val shownOnHome = o == Origin.USER   // lastError = vpn_failed, and the user is looking at the screen
            if (!(alert || retry || shownOnHome)) silent += "origin=$o armed=$armed lockdown=$lockdown"
        }
        assertTrue("refused with no alert, no retry and nobody looking: $silent", silent.isEmpty())
    }
    @Test fun theAlertAndItsGuardsKeepTheirMeaning() {
        assertTrue(StartFailPolicy.fgsRefusedAlert(armed = true, systemStart = false))
        assertTrue(StartFailPolicy.fgsRefusedAlert(armed = true, systemStart = true))
        assertFalse("a user start that is refused shows the Home error, not a stopped alert", StartFailPolicy.fgsRefusedAlert(armed = false, systemStart = false))
    }
    @Test fun theServiceAsksThePolicyBeforeTheRefusedAlert() {
        assertTrue(flat.contains("if(StartFailPolicy.fgsRefusedAlert(Watchdog.isArmed(this),startedBySystem))WatchdogRestart.fgsRefused("))
    }
    @Test fun aSystemStartThatIsRefusedAlertsEvenWhenTheFilterWasNeverStarted() {
        assertTrue(StartFailPolicy.fgsRefusedAlert(armed = false, systemStart = true))
    }
}
