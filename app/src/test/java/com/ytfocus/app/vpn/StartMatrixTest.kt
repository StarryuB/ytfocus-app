package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * docs/START_MATRIX.md against the code: the per-origin table is rebuilt here from the policy objects, and the exits of onStartCommand are
 * counted and checked in the source. Read from the code, NOT COMPILED, NOT RUN.
 */
class StartMatrixTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg p: String) = p.map { File(it) }.first { it.isFile }
    private val doc: String by lazy { file("docs/START_MATRIX.md", "../docs/START_MATRIX.md", "app/docs/START_MATRIX.md").readText() }
    private val flat: String by lazy { file("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().filterNot { it.isWhitespace() } }
    private val body: String by lazy { flat.substringAfter("overridefunonStartCommand(").substringBefore("privatefunbuildRunningNotification") }

    private class Origin(val name: String, val hasIntent: Boolean, val wd: Boolean, val boot: Boolean, val action: String?)
    private val origins = listOf(
        Origin("user Start", true, false, false, YtVpnService.ACTION_START),
        Origin("watchdog tick", true, true, false, null),
        Origin("boot or app update", true, false, true, null),
        Origin("Always-on VPN", true, false, false, "android.net.VpnService"),
        Origin("sticky restart (null intent)", false, false, false, null))

    private fun yn(b: Boolean) = if (b) "yes" else "no"
    private fun ms(v: Long?) = v?.toString() ?: "none"
    private fun row(o: Origin, armed: Boolean): String {
        val sys = StartPolicy.isSystemStart(o.action)
        val ok = StartGate.watchdogStartAllowed(o.wd, armed) && StartGate.stickyStartAllowed(o.hasIntent, armed)
        val head = "| ${o.name} | ${if (armed) "armed" else "disarmed"} |"
        if (!ok) return "$head refused, ignored start | - | - | - | - | - | - |"
        return "$head accepted | ${yn(StartFailPolicy.fgsRefusedAlert(armed, sys))} | ${ms(StartFailPolicy.retryDelayMs(armed, o.wd, o.boot, false, false, sys))} | " +
            "${ms(StartFailPolicy.retryDelayMs(armed, o.wd, o.boot, true, false, sys))} | ${yn(StartFailPolicy.lockdownAlert(true, o.wd, armed, o.boot, sys))} | " +
            "${yn(StartPolicy.clearsStaleAlertsOnAccept(o.wd, o.boot))} | ${yn(ArmPolicy.userStart(o.hasIntent, o.action, o.wd))} |"
    }

    @Test fun thePerOriginTableIsExactlyWhatThePoliciesDecide() {
        val lines = doc.split('\n')
        for (o in origins) for (armed in listOf(true, false)) assertTrue(row(o, armed), lines.contains(row(o, armed)))
        val rows = lines.count { l -> origins.any { l.startsWith("| ${it.name} | ") } }
        assertEquals("one row per origin and state, nothing else", origins.size * 2, rows)
    }

    @Test fun theExitCountsAreTheOnesTheDocSays() {
        assertEquals(3, Regex("returnSTART_STICKY").findAll(body).count())
        assertEquals(11, Regex("returnSTART_NOT_STICKY").findAll(body).count())
        assertTrue(doc.contains("3 exits return START_STICKY and 11 return START_NOT_STICKY"))
    }

    @Test fun everyNotStickyExitEndsTheRunByFailStartOrByItsOwnStopSelf() {
        for (m in Regex("returnSTART_NOT_STICKY").findAll(body)) {
            val pre = body.substring(maxOf(0, m.range.first - 160), m.range.first)
            assertTrue(pre, pre.contains("failStart(") || pre.contains("stopSelf(startId)"))
        }
    }

    @Test fun beforeStartForegroundTheStartFamilyCanOnlyReturnThroughTheTwoBranchesThatAreAllowedTo() {
        val seg = body.substringAfter("valfromWatchdog=").substringBefore("if(!startForegroundCompat(buildRunningNotification(nm)))")
        assertEquals("the ignored start and the already-up start", 2, Regex("return").findAll(seg).count())
        val ignored = seg.substringAfter("watchdogstartafterStopignored").substringBefore("returnSTART_NOT_STICKY")
        assertTrue(ignored.contains("startForegroundCompat("))
        val up = seg.substringAfter("StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING){").substringBefore("returnSTART_STICKY}")
        for (bad in listOf("startForeground", "stopSelf", "tearDown", "failStart")) assertFalse("an already-up start does nothing: $bad", up.contains(bad))
    }

    @Test fun theRefreshWithATunnelOnlyRebuildsTheNotification() {
        val up = body.substringAfter("StartPolicy.Kind.REFRESH){").substringBefore("returnSTART_STICKY")
        assertTrue(up.contains("nm.notify(1,buildRunningNotification(nm))"))
        for (bad in listOf("startForeground", "stopSelf", "tearDown")) assertFalse(bad, up.contains(bad))
    }

    @Test fun onlyTheLastLineOfASuccessfulStartArmsTheWatchdogAfterBothStaleChecks() {
        assertEquals(1, Regex(Regex.escape("Watchdog.arm(this,resetDown=")).findAll(body).count())
        val arm = body.indexOf("Watchdog.arm(this,resetDown=")
        assertTrue(arm > body.lastIndexOf("startStillCurrent("))
        assertTrue(body.substring(arm).contains("returnSTART_STICKY"))
    }

    @Test fun theDocHasNoEmDashAndNoLaneName() {
        assertFalse(doc.contains('\u2014'))
        assertFalse(doc.contains("lane/"))
    }
}
