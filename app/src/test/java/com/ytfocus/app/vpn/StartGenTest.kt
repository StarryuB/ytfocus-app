package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** lane/start-race. A tearDown on the recover thread spends up to 500 ms joining the tun thread; a Start that arrives in that time (vpnInterface is already null) opens a new run, and the
 *  old tearDown then finished with stopSelf(), isRunning=false and tunThread=null: it killed or hid the NEW run. The steps after the join belong to the run that began them. */
class StartGenTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText() }

    @Test fun aTearDownMayFinishWhenNoStartCameInBetween() = assertTrue(StartRace.tearDownMayFinish(genAtBegin = 3, genNow = 3))
    @Test fun aTearDownMustNotFinishOverANewerStart() = assertFalse(StartRace.tearDownMayFinish(genAtBegin = 3, genNow = 4))

    @Test fun everyRealStartBumpsTheGenerationAndTearDownGuardsItsLateSteps() {
        val start = svc.substringAfter("override fun onStartCommand").substringBefore("val startEp")
        assertTrue("a start that opens a run must bump startGen", start.contains("startGen.incrementAndGet()"))
        val td = svc.substringAfter("private fun tearDown(").substringBefore("override fun onTaskRemoved")
        assertTrue(td.contains("val gen = startGen.get()"))
        for (step in listOf("tunthread", "foreground", "stopSelf", "isRunning")) {
            val s = td.substringAfter("t.step(\"$step\")").substringBefore("t.step(\"").substringBefore("\n    }\n")
            assertTrue("step $step must check tearDownMayFinish: $s", s.contains("tearDownMayFinish(gen, startGen.get())"))
        }
    }
}
