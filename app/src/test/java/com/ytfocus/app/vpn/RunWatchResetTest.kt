package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/status-fixes (2). EchWatch.count and ProxyWatch.count belong to one filter run: a new start resets both, or the ECH and PROXY
 * Status rows stay for ever after the cause is fixed. RED: resetRun does not exist (compile error). NOT RUN (no gradle by instruction).
 */
class RunWatchResetTest {
    @get:org.junit.Rule val state = com.ytfocus.app.ProcessStateRule()   /* test-reliability2: EchWatch is process-wide (the rule resets it and keeps the timeout); ProxyWatch is reset by resetRun() in the test body */
    @org.junit.After fun clearWatch() { resetRun() }

    @Test fun resetRunZeroesBothCounters() {
        resetRun()
        assertTrue(ProxyWatch.observe("CONNECT www.youtube.com:443 HTTP/1.1\r\n".toByteArray(Charsets.ISO_8859_1)))
        assertTrue(EchWatch.observe(true, "front.example.net", true))
        assertEquals(1, ProxyWatch.count); assertEquals(1, EchWatch.count)
        resetRun()
        assertEquals(0, ProxyWatch.count); assertEquals(0, EchWatch.count)
        assertEquals(0, EchWatch.unknownCount)
    }
    @Test fun serviceStartCallsResetRunNextToTheEvidenceReset() {
        val f = java.io.File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").let { if (it.exists()) it else java.io.File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
        val s = f.readText().filterNot { it.isWhitespace() }
        assertTrue(s.contains("InjectEvidence.tracker.reset()resetRun()") || s.contains("InjectEvidence.tracker.reset()com.ytfocus.app.vpn.resetRun()"))
    }
}
