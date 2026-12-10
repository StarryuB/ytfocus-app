package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* The rebuild threads (link change, browser change) and the crash-recovery thread check epoch.isCurrent(ep), then call tearDown() with no epoch.
   Check and act are two steps: a Stop and a Start that land between them leave the gate open for the NEW run (Start rearms it), so the old thread's tearDown kills it.
   The model below uses the real RunEpoch and TearDownGate and runs every interleaving of {check, act} (old thread) with {Stop, Start} (main thread).
   Not compiled, not run. */
class TearDownEpochTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val raw by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val flat by lazy { raw.filterNot { it.isWhitespace() } }

    private class Model {
        val epoch = RunEpoch(); val gate = TearDownGate(); var torn = 0
        /* what tearDown does for the effects that matter here: gate, epoch bump, one teardown of whatever run is live */
        fun stop() { if (gate.begin()) { epoch.bump(); torn++ } }
        fun start() { gate.rearm() }
        fun oldThreadAct(ep: Int) { if (gate.beginFor(ep, epoch)) { epoch.bump(); torn++ } }
    }

    /* steps: C = old thread checks isCurrent(ep), S = Stop, T = Start, A = old thread's tearDown */
    private val orders = listOf("CATS".toList() /* A before Stop: legal, tears run 1 */, "CSAT".toList(), "CSTA".toList(), "SCAT".toList(), "SCTA".toList(), "SCTA".toList())
    private fun run(order: List<Char>): Int {
        val m = Model(); val ep = m.epoch.current(); var passed = false
        for (s in order) when (s) {
            'C' -> passed = m.epoch.isCurrent(ep)
            'S' -> m.stop()
            'T' -> m.start()
            'A' -> if (passed) m.oldThreadAct(ep)
        }
        return m.torn
    }

    @Test fun stopThenStartBetweenCheckAndActDoesNotKillTheNewRun() {
        /* C S T A: the check passed on run 1, Stop tore it down, Start opened run 2, then the old thread's tearDown arrives. Run 2 must survive: one teardown in total (the Stop's). */
        assertEquals(1, run("CSTA".toList()))
    }
    @Test fun stopBetweenCheckAndActIsNotTornDownTwice() { assertEquals(1, run("CSAT".toList())) }
    @Test fun theOldThreadActingFirstTearsDownRunOneOnce() { assertEquals(1, run("CAST".toList())) }
    @Test fun aStopBeforeTheCheckMakesTheOldThreadSkip() { assertEquals(1, run("SCTA".toList())); assertEquals(1, run("SCAT".toList())) }
    @Test fun aTearDownWithoutARunNumberStillWorks() {
        val g = TearDownGate(); val e = RunEpoch()
        assertTrue(g.beginFor(null, e)); assertFalse(g.beginFor(null, e))
        g.rearm(); e.bump(); assertTrue(g.beginFor(null, e))
    }
    @Test fun aCurrentRunNumberTearsDownOnce() {
        val g = TearDownGate(); val e = RunEpoch(); val ep = e.current()
        assertTrue(g.beginFor(ep, e)); assertFalse(g.beginFor(ep, e))
    }
    @Test fun aStaleRunNumberNeverOpensTheGateOfANewRun() {
        val g = TearDownGate(); val e = RunEpoch(); val ep = e.current()
        assertTrue(g.begin()); e.bump(); g.rearm()
        assertFalse(g.beginFor(ep, e))
        assertTrue("the new run can still tear down", g.begin())
    }

    @Test fun theThreeCheckingThreadsPassTheirRunNumber() {
        assertEquals(3, Regex(Regex.escape("tearDown(onlyRun=ep)")).findAll(flat).count())
    }
    @Test fun tearDownDecidesOnTheRunNumberInsideTheGate() {
        assertTrue(flat.contains("privatefuntearDown(stopStartId:Int?=null,onlyRun:Int?=null)"))
        assertTrue(flat.contains("if(!tearDownGate.beginFor(onlyRun,epoch))"))
    }
    @Test fun thePackageReceiverFieldIsVolatile() {
        assertTrue(flat.contains("@Volatileprivatevarpkgreceiver".replace("pkgreceiver", "pkgReceiver") + ":android.content.BroadcastReceiver?=null"))
    }
}
