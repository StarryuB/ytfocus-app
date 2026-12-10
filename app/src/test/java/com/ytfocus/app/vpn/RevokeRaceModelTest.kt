package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * Revoke, destroy, stopSelf and tearDown of YtVpnService against a running flow, a concurrent watchdog tick and the recover thread.
 * Read from the code, NOT COMPILED, NOT RUN.
 *
 * Questions and answers (file:line are in the commit report):
 *  1. Can the tun fd be closed twice? No hole: every close goes through the ParcelFileDescriptor (idempotent), no raw fd number is
 *     kept, and the streams made from its FileDescriptor are never closed by the service. Pinned below (GREEN).
 *  2. Can the service keep running after a revoke (zombie)? No hole found: every tearDown that is not stopped by a newer start ends in
 *     stopSelf, and a start only opens a run once the old tun field is null (StartGate.step), so the old tearDown cannot touch the new run.
 *  3. Is startForeground called after stopSelf? No: the paths that stop without startForeground are the Stop and Refresh intents, which
 *     are sent with startService (StopPolicy.needsForegroundStart(isStop = true) is false).
 *  4. HOLE (low): a tearDown that no Stop intent owns (recover thread, revoke, destroy, a failed start) ends with an unnumbered stopSelf().
 *     The system takes a start that was queued but has not reached onStartCommand yet down with the service. stopSelf(id) is ignored
 *     when a newer start was queued after id, which is the documented purpose of the numbered form. The fix: remember the last id seen
 *     and pass it ([StopTarget]).
 */
class RevokeRaceModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun dir() = listOf(File("src/main/java/com/ytfocus/app/vpn"), File("app/src/main/java/com/ytfocus/app/vpn")).first { it.isDirectory }
    private val flat: String by lazy { File(dir(), "YtVpnService.kt").readText().filterNot { it.isWhitespace() } }

    /** The system rule for stopSelf: the numbered form stops only when no newer start was queued; the plain form always stops. */
    private fun stopsService(target: Int?, latestQueued: Int) = target == null || target == latestQueued

    @Test fun aTearDownWithoutAStopIntentNamesTheLastStartItSaw() {
        assertEquals("a Stop intent keeps its own id", 5, StopTarget.id(5, 7))
        assertEquals("no Stop intent: the last start the service saw", 7, StopTarget.id(null, 7))
        assertNull("no start seen yet: nothing to name", StopTarget.id(null, 0))
    }

    @Test fun aQueuedStartIsNeverTakenDownWithTheRunThatEnds() {
        // (last id the service saw, latest id queued, the service must stop)
        val cases = listOf(
            Triple(1, 1, true),    // nothing queued meanwhile: the run ends and the service with it
            Triple(1, 2, false),   // a start (watchdog tick, user Start) is queued but has not reached onStartCommand: it must survive
            Triple(2, 2, true))    // that start was already handled: it opened its own run, the late steps of the old tearDown are skipped by startGen
        for ((seen, latest, stops) in cases) {
            assertEquals("seen=$seen latest=$latest", stops, stopsService(StopTarget.id(null, seen), latest))
        }
        // the Stop intent's own id keeps working as before
        assertTrue(stopsService(StopTarget.id(9, 3), 9))
        assertFalse(stopsService(StopTarget.id(9, 3), 10))
    }

    @Test fun theServiceRecordsEveryStartIdFirstAndTearDownStopsByIt() {
        assertTrue("field", flat.contains("@VolatileprivatevarlastStartId=0"))
        val head = flat.substringAfter("overridefunonStartCommand(").substringBefore("Log.i(TAG,\"stoprequestedviaintent\")")
        assertTrue(head, head.contains("lastStartId=startId"))
        val td = flat.substringAfter("privatefuntearDown(").substringBefore("overridefunonTaskRemoved")
        assertTrue(td, td.contains("valid=StopTarget.id(stopStartId,lastStartId);if(id!=null)stopSelf(id)elsestopSelf()"))
        assertEquals("the only unnumbered stopSelf is the else of that line", 1, Regex(Regex.escape("stopSelf()")).findAll(flat).count())
    }

    @Test fun theTunFdIsClosedOnlyThroughTheParcelFileDescriptor() {
        val all = dir().listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }.filterNot { it.isWhitespace() }
        for (bad in listOf("detachFd(", "getFd(", "Os.close(", ".dup(", "adoptFd(", "fromFd(")) assertFalse(bad, all.contains(bad))
        assertFalse("the service must not close the streams made from the pfd's FileDescriptor", flat.contains("input.close()") || flat.contains("output.close()"))
        assertEquals("two close sites: the tearDown step and abortStaleStart", 2, Regex(Regex.escape("vpnInterface?.close()")).findAll(flat).count())
        assertTrue(flat.contains("t.step(\"tunfd\"){try{vpnInterface?.close()}finally{vpnInterface=null}}"))
        assertTrue(flat.contains("runCatching{vpnInterface?.close()}vpnInterface=null"))
    }

    @Test fun aNewRunOpensOnlyOnceTheOldTunFieldIsNull() {
        val i = flat.indexOf("if(StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING)"); assertTrue(i > 0)
        assertTrue(i < flat.indexOf("tearDownGate.rearm()"))
        assertTrue(i < flat.indexOf("startGen.incrementAndGet()"))
        // and the tun field is nulled by the tearDown step only after the close, so no start can see a half closed fd as "no tunnel"
        assertTrue(flat.contains("t.step(\"tunfd\"){try{vpnInterface?.close()}finally{vpnInterface=null}}"))
    }

    @Test fun onlyTheStopAndRefreshIntentsStopWithoutStartForegroundAndTheyAreSentWithStartService() {
        assertFalse(StopPolicy.needsForegroundStart(isStop = true))
        val refresh = flat.substringAfter("StartPolicy.Kind.REFRESH").substringBefore("valfromWatchdog")
        assertFalse(refresh.contains("startForeground"))
        val ignored = flat.substringAfter("watchdogstartafterStopignored").substringBefore("returnSTART_NOT_STICKY")
        assertTrue("the ignored start satisfies startForeground before it stops", ignored.indexOf("startForegroundCompat(") in 0 until ignored.indexOf("stopSelf(startId)"))
    }
}
