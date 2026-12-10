package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* A Stop intent that reaches a service whose tearDown already ran (second Stop, Stop after onRevoke or a crash teardown): the gate is closed, tearDown does nothing,
   and nothing would end this start. The branch itself removes the foreground state and stops by its own id. */
class StopWhenGateClosedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { svc.filterNot { it.isWhitespace() } }

    private fun branch(): String {
        val i = flat.indexOf("Log.i(TAG,\"stoprequestedviaintent\")"); assertTrue(i >= 0)
        return flat.substring(i, flat.indexOf("if(StartPolicy.kind(intent?.action)==StartPolicy.Kind.REFRESH)", i))
    }
    @Test fun theSecondTearDownIsANoOp() { val g = TearDownGate(); assertTrue(g.begin()); assertFalse(g.begin()) }
    @Test fun theBranchStopsForegroundAndItsOwnStartIdAfterTearDown() {
        val b = branch()
        val t = b.indexOf("tearDown(stopStartId=startId)"); assertTrue(t >= 0)
        assertTrue(b.indexOf("stopForeground(STOP_FOREGROUND_REMOVE)") > t)
        assertTrue(b.indexOf("stopSelf(startId)") > b.indexOf("stopForeground("))
        assertTrue(b.endsWith("stopSelf(startId)returnSTART_NOT_STICKY}"))
    }
    @Test fun itStillDisarmsTheWatchdogFirst() { val b = branch(); assertTrue(b.indexOf("Watchdog.disarm(this)") in 0 until b.indexOf("tearDown(")) }
    @Test fun itNeverUsesAnUnnumberedStopSelf() { assertFalse(branch().contains("stopSelf()")) }
}
