package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class Critic9Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg paths: String) = paths.map { File(it) }.first { it.isFile }.readText()
    private val vpn = "src/main/java/com/ytfocus/app/vpn/"
    private val svc by lazy { read(vpn + "YtVpnService.kt", "app/" + vpn + "YtVpnService.kt").filterNot { it.isWhitespace() } }
    private val wd by lazy { read(vpn + "Watchdog.kt", "app/" + vpn + "Watchdog.kt").filterNot { it.isWhitespace() } }
    private val wr by lazy { read(vpn + "WatchdogRestart.kt", "app/" + vpn + "WatchdogRestart.kt").filterNot { it.isWhitespace() } }
    private fun res(dir: String) = read("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml")

    /* E3: the "no next alarm" alert is its own alert: own flag, own id, own text, and it ends when an alarm can be set again, not when a start succeeds */
    @Test fun noAlarmAlertEndsWhenAnAlarmIsSetAgain() {
        val f = MemoryFlag(); var shown = 0; var cleared = 0
        assertTrue(WatchdogRestart.noAlarm({ shown++ }, f, AlarmKind.NONE) { cleared++ })
        assertEquals(1, shown); assertTrue(f.shown)
        assertFalse(WatchdogRestart.noAlarm({ shown++ }, f, AlarmKind.INEXACT) { cleared++ })
        assertEquals("cleared once an alarm is set", 1, cleared); assertFalse(f.shown)
        assertFalse(WatchdogRestart.noAlarm({ shown++ }, f, AlarmKind.EXACT) { cleared++ })
        assertEquals("nothing to clear the second time", 1, cleared)
    }
    @Test fun takeShownOfTheRestartFlagDoesNotTouchTheNoAlarmFlag() {
        val restart = MemoryFlag(); val noAlarm = MemoryFlag()
        WatchdogRestart.noAlarm({}, noAlarm, AlarmKind.NONE)
        assertFalse(WatchdogRestart.takeShown(restart))
        assertTrue(noAlarm.shown)
    }
    @Test fun receiverUsesTheOwnFlagAndAlert() {
        assertTrue(wd.contains("Watchdog.noAlarmFlag(ctx)"))
        assertTrue(wd.contains("StopAlert.showNoAlarm(ctx)"))
        assertFalse("must not reuse the stopped alert", wd.contains("noAlarm({StopAlert.show(ctx)}"))
        assertTrue(wr.contains("alert_noalarm_text") && wr.contains("alert_noalarm_title"))
    }
    @Test fun runningTickAlsoChecksTheAlarmItSet() {
        val line = read(vpn + "Watchdog.kt", "app/" + vpn + "Watchdog.kt").lines().first { it.contains("YtVpnService.isRunning.value) {") }
        assertTrue(line, line.contains("noAlarm("))
    }
    @Test fun alertTextsExistInBothLanguages() {
        for (d in listOf("values", "values-vi")) { val r = res(d); assertTrue(d, r.contains("name=\"alert_noalarm_title\"") && r.contains("name=\"alert_noalarm_text\"")) }
    }

    /* E4 */
    @Test fun aUserStartNeverCountsDisarmsOrAlerts() {
        for (n in listOf(1, 7, 8)) { val d = CaFailPolicy.onFailure(n, countable = false); assertFalse(d.disarm); assertFalse(d.alert) }
    }
    @Test fun aWatchdogStartStillFollowsTheSixRetryRule() {
        assertFalse(CaFailPolicy.onFailure(6, countable = true).disarm)
        val d = CaFailPolicy.onFailure(7, countable = true); assertTrue(d.disarm && d.alert)
    }
    @Test fun aThrowingCaAlertDoesNotSetTheFlag() {
        val f = MemoryFlag()
        WatchdogRestart.caFailedAlert({ throw IllegalStateException() }, f)
        assertFalse(f.shown)
        var n = 0; WatchdogRestart.caFailedAlert({ n++ }, f)
        assertEquals(1, n); assertTrue(f.shown)
    }
    @Test fun serviceCountsOnlyWatchdogStarts() {
        assertTrue(svc.contains("CaFailPolicy.onFailure(n,fromWatchdog)"))
        assertTrue(svc.contains("valn=if(fromWatchdog)Watchdog.bumpCaFail(this)else0"))
        assertTrue(svc.contains("WatchdogRestart.caFailedAlert("))
        assertTrue(wd.contains("putExtra(YtVpnService.EXTRA_FROM_WATCHDOG,true)"))
    }

    /* item 9: a watchdog start that arrives after the user's Stop disarmed it must not restart the filter */
    @Test fun watchdogStartAfterStopIsRefused() {
        assertFalse(StartGate.watchdogStartAllowed(fromWatchdog = true, armed = false))
        assertTrue(StartGate.watchdogStartAllowed(fromWatchdog = true, armed = true))
        assertTrue("a user start is always valid", StartGate.watchdogStartAllowed(fromWatchdog = false, armed = false))
    }
    @Test fun serviceChecksItBeforeOpening() {
        val g = svc.indexOf("StartGate.watchdogStartAllowed(")
        val step = svc.indexOf("StartGate.step(vpnInterface!=null)")
        assertTrue(g in 0 until step)
    }
}
