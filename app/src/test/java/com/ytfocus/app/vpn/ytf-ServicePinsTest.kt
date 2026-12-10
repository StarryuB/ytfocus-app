package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Pins (GREEN when added, RED if someone removes the behaviour): a start that succeeds and then stops itself, and tearDown idempotence. */
class ServicePinsStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText()
    private fun body(sig: String): String {
        val i = src.indexOf(sig); assertTrue("$sig not found", i >= 0)
        var depth = 0; var j = src.indexOf('{', i); val start = j
        while (j < src.length) { if (src[j] == '{') depth++ else if (src[j] == '}') { depth--; if (depth == 0) break }; j++ }
        return src.substring(start, j)
    }

    /* (c) the service accepts a start (startForegroundService returned) and then ends it itself */
    @Test fun noBrowserDisarmsTheWatchdog() { assertTrue(StartGate.disarmsWatchdog(browserFound = false)); assertFalse(StartGate.disarmsWatchdog(browserFound = true)) }
    @Test fun missingConsentDisarmsTheWatchdog() { assertTrue(StartGate.disarmsWatchdogForConsent(consentMissing = true)) }
    @Test fun caFailureGoesThroughTheRetryPolicy() {
        /* decided by Main (21:46): 6 retries with the back-off, then disarm and one alert; the disarm is never unconditional */
        val b = body("override fun onStartCommand")
        val caBlock = b.substring(b.indexOf("if (!proxyOk)"), b.indexOf("val builder = Builder()"))
        assertTrue(caBlock.contains("CaFailPolicy.onFailure("))
        assertTrue("disarm only when the policy says so", Regex("""if \(\w+\.disarm\) Watchdog\.disarm""").containsMatchIn(caBlock))
        assertEquals(1, Regex("Watchdog\\.disarm").findAll(caBlock).count())
        assertTrue(caBlock.contains("failStart("))   /* failStart ends with tearDown() */
    }
    @Test fun aStartThatTheSystemAcceptedNeverRaisesTheWatchdogAlert() {
        var shown = 0
        assertTrue(WatchdogRestart.attempt({ /* startForegroundService returned, service stops itself later */ }, { shown++ }, MemoryFlag()))
        assertEquals(0, shown)
    }

    /* tearDown idempotence: stop twice, stop then revoke, destroy after stop => one effect */
    @Test fun tearDownStartsWithTheGate() {
        val b = body("private fun tearDown(")
        assertTrue("first statement of tearDown must be the gate", b.trimStart('{').trimStart().startsWith("if (!tearDownGate.beginFor(onlyRun, epoch))"))
    }
    @Test fun everyEndOfTheServiceGoesThroughTearDown() {
        for (sig in listOf("override fun onRevoke", "override fun onDestroy", "override fun onStartCommand")) assertTrue("$sig must call tearDown", body(sig).contains("tearDown("))
    }
    @Test fun gateRearmsOnlyForARealStart() {
        val b = body("override fun onStartCommand")
        /* the "already running" return is StartGate.step(vpnUp) == NOTHING; it must come before the rearm */
        val g = b.indexOf("if (StartGate.step(vpnInterface != null) == StartGate.Step.NOTHING) {")
        assertTrue("running-start return missing", g >= 0)
        assertTrue(g < b.indexOf("tearDownGate.rearm()"))
        assertEquals(StartGate.Step.NOTHING, StartGate.step(vpnUp = true))
        assertEquals(StartGate.Step.OPEN, StartGate.step(vpnUp = false))
    }
    @Test fun stopTwiceAndStopThenRevokeHaveOneEffect() {
        val g = TearDownGate(); var effects = 0
        fun tearDown() { if (g.begin()) effects++ }
        tearDown(); tearDown()           /* Stop twice */
        tearDown()                       /* then onRevoke */
        assertEquals(1, effects)
        g.rearm(); tearDown(); assertEquals("a new run tears down once more", 2, effects)
    }
}
