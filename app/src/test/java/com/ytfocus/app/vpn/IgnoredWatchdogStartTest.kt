package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* A watchdog start that is ignored after the user's Stop has already called startForeground. tearDown's once-per-run gate is closed by that Stop, so
   tearDown does nothing: the branch itself must remove the foreground state and stop by id (a newer Start survives). */
class IgnoredWatchdogStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { svc.filterNot { it.isWhitespace() } }

    private fun branch(): String {
        val i = flat.indexOf("Log.w(TAG,\"watchdogstartafterStopignored\")"); assertTrue(i >= 0)
        return flat.substring(i, flat.indexOf("stopRequested=false", i))
    }
    @Test fun theGateIsClosedSoTearDownIsANoOpAfterAStop() {
        val g = TearDownGate(); assertTrue(g.begin())   /* the Stop's tearDown */
        assertFalse("the ignored start's tearDown does nothing", g.begin())
    }
    @Test fun theBranchStopsForegroundAndStopsItsOwnStartId() {
        val b = branch()
        assertTrue(b.contains("tearDown(stopStartId=startId)"))
        assertTrue("stopForeground must follow", b.indexOf("stopForeground(STOP_FOREGROUND_REMOVE)") > b.indexOf("tearDown(stopStartId=startId)"))
        assertTrue("stopSelf(startId) must follow", b.indexOf("stopSelf(startId)") > b.indexOf("stopForeground("))
        assertTrue(b.endsWith("stopSelf(startId)returnSTART_NOT_STICKY}"))
    }
    @Test fun itNeverUsesAnUnnumberedStopSelf() { assertFalse(branch().contains("stopSelf()")) }
}
