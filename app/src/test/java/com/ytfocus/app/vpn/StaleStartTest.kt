package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class StaleStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { com.ytfocus.app.SrcPin.flat(svc)   /* test-reliability6: comments are dropped before the pins read it */ }

    @Test fun aTearDownDuringTheStartMakesItStale() {
        val e = RunEpoch(); val ep = e.current()
        assertTrue(StartRace.startStillCurrent(e.isCurrent(ep), false))
        e.bump()   /* tearDown on another thread */
        assertFalse(StartRace.startStillCurrent(e.isCurrent(ep), false))
    }
    @Test fun aStopDuringTheStartMakesItStale() { assertFalse(StartRace.startStillCurrent(true, true)) }
    @Test fun serviceTakesTheEpochRightAfterTheRearm() {
        val rearm = flat.indexOf("tearDownGate.rearm()"); val take = flat.indexOf("valstartEp=epoch.current()")
        assertTrue(rearm in 0 until take)
    }
    @Test fun serviceChecksBeforeIsRunningAndBeforeTheTunLoop() {
        val a = flat.indexOf("StartRace.startStillCurrent(epoch.isCurrent(startEp),stopRequested)")
        val run = flat.indexOf("isRunning.value=true")
        val b = flat.indexOf("StartRace.startStillCurrent(epoch.isCurrent(startEp),stopRequested)", a + 10)
        val tun = flat.indexOf("tunRunning=true")
        assertTrue("first check before isRunning=true", a in 0 until run)
        assertTrue("second check before the tun loop starts", b in run until tun)
        assertTrue(flat.contains("privatefunabortStaleStart()"))
    }
    @Test fun theAbortDoesNotCallTearDown() {
        /* the KDoc of tearDown used to be the end marker; comments are stripped now, so the next declaration is */
        val body = com.ytfocus.app.SrcPin.between(flat, "privatefunabortStaleStart()", "privatefuntearDown(")
        assertFalse("its gate is already used by the other tearDown", body.contains("tearDown("))
        assertTrue(body.contains("vpnInterface?.close()")); assertTrue(body.contains("isRunning.value=false"))
    }
}
