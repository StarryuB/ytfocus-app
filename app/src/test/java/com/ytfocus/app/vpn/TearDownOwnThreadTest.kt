package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** tearDown joined the field tunThread AFTER closing the fd. A start that began in between (the fd is already null) had set the field to the NEW run's tun thread, so the old tearDown waited up to
 *  500 ms for a thread that is meant to live. It must join the thread it captured when it began. The tcpBridge a run published is cleared by that run only when it is still its own (like udpNat). Read from the code, NOT COMPILED, NOT RUN. */
class TearDownOwnThreadTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy { listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() } }

    @Test fun tearDownCapturesItsTunThreadBeforeAnyStep() {
        val td = flat.indexOf("privatefuntearDown(")
        val cap = flat.indexOf("valtun=tunThread", td)
        assertTrue(cap > td)
        assertTrue("before the first step", cap < flat.indexOf("valt=TearDownSteps", td))
    }
    @Test fun theJoinWaitsForTheCapturedThread() {
        assertTrue(flat.contains("if(tun!==Thread.currentThread())tun?.join(500)"))
        assertFalse(flat.contains("tunThread?.join(500)"))
        assertTrue("the field is still cleared only by the run that began", flat.contains("tearDownMayFinish(gen,startGen.get()))tunThread=null"))
    }
    @Test fun aRunClearsItsTcpBridgeOnlyWhenItIsStillItsOwn() {
        assertTrue(flat.contains("tcpBridgeRef=RunScoped.clearIfSame(tcpBridgeRef,tcpBridge)"))
        assertFalse(flat.contains("tcpBridgeRef=null"))
    }
}
