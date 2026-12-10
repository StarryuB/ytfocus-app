package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** isRunning and lastError are shared by every instance of the service (companion), but the generation that guards the late steps of a tearDown was a field of the instance.
 *  A recover thread of an instance that a Stop already ended (it waits in tunThread.join(500)) then still saw its own generation unchanged and set isRunning to false over the next
 *  instance's running filter: Home showed Start over a running filter. The generation must be shared like isRunning. tools/arm-disarm-race-test.js has the model. Read from the code, NOT COMPILED, NOT RUN. */
class ArmDisarmRacePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy { listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() } }

    @Test fun theGenerationIsDeclaredNextToIsRunningInTheCompanion() {
        val gen = flat.indexOf("valstartGen=java.util.concurrent.atomic.AtomicInteger()")
        assertTrue(gen > 0)
        assertEquals("declared once", 1, Regex(Regex.escape("valstartGen=")).findAll(flat).count())
        assertTrue("inside the companion object, before the first instance field", gen < flat.indexOf("privatevarvpnInterface"))
        assertTrue(flat.indexOf("valisRunning=MutableStateFlow(false)") < gen)
    }
    @Test fun everyStartAndTearDownStillUsesIt() {
        assertTrue(flat.contains("startGen.incrementAndGet()"))
        assertTrue(flat.contains("valgen=startGen.get()"))
        assertTrue(Regex(Regex.escape("tearDownMayFinish(gen,startGen.get())")).findAll(flat).count() >= 3)
    }
}
