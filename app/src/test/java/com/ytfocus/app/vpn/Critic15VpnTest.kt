package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Critique 15 on the start-failure path (lane critic15-vpn), checked against the code:
   3. A boot or update start that finds no browser retried after 20 s, and the watchdog's next miss then counted as the second one: the watchdog disarmed for good after ~20 s of Chrome being replaced.
      Now: the retry waits at least 60 s for that reason, and a miss counts only when 5 min have passed since the last counted one (Chrome mid-update can take minutes).
   4. notifyCaFailed shared the ALERTED flag with the stopped / fgsRefused alerts: once one of them was shown, a CA failure posted nothing. Own flag, cleared by a successful start (arm).
   8. A sticky restart or an Always-on start (null / VpnService action) with the watchdog armed has a tick pending: no "leave lockdown" alert at once.
      Updated in lane/system-start-retry: the "tick pending" assumption did not hold after an app force-stop (alarm cleared, armed flag still true), so a failed system start is now retried like a boot start (retryDelayMs, SystemStartRetryTest). The no-alert pin stays.
  16. A Stop while a boot start was failing must not leave a retry alarm behind: no retry when stopRequested, and failStart disarms after scheduling if a Stop came in meanwhile. */
class Critic15VpnTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }
    private val wd by lazy { read("src/main/java/com/ytfocus/app/vpn/Watchdog.kt", "app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt").filterNot { it.isWhitespace() } }
    private fun between(s: String, a: String, b: String): String { val i = s.indexOf(a); assertTrue("$a exists", i >= 0); val j = s.indexOf(b, i + a.length); assertTrue("$b follows", j > i); return s.substring(i, j) }

    // 3
    @Test fun aBootStartThatFindsNoBrowserWaitsAtLeastAMinute() {
        val d = StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = true, noBrowser = true)
        assertNotNull(d); assertTrue("was $d", d!! >= 60_000L)
        assertEquals("other failures keep the short boot retry", BOOT_RESTART_MS, StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = true, noBrowser = false))
    }
    @Test fun aMissCountsOnlyFiveMinutesAfterTheLastCountedOne() {
        val t = 1_000_000L
        assertEquals(1, NoBrowserCount.next(0, null, t))
        assertEquals("boot miss, then the watchdog 20 s later: still one", 1, NoBrowserCount.next(1, t, t + 20_000))
        assertEquals(1, NoBrowserCount.next(1, t, t + 299_999))
        assertEquals(2, NoBrowserCount.next(1, t, t + 300_000))
        assertEquals("a clock that went back does not count", 1, NoBrowserCount.next(1, t, t - 5))
    }
    @Test fun theMissCounterUsesThatRule() {
        assertTrue(between(wd, "funbumpNoBrowser(", "privateconstvalALERTED").contains("NoBrowserCount.next("))
    }
    @Test fun theNoBrowserBranchTellsFailStartTheReason() {
        assertTrue(flat.contains("if(StartGate.disarmsOnMissingBrowser(fromWatchdog,noBrowserN,fromBoot,startedBySystem))Watchdog.disarm(this)failStart(fromWatchdog,fromBoot,noBrowser=true)"))
    }
    // 4
    @Test fun theCaFailedNoticeHasItsOwnEpisodeFlag() {
        assertTrue(between(flat, "privatefunnotifyCaFailed()", "}catch").contains("Watchdog.caAlertFlag(this)"))
        assertFalse(between(flat, "privatefunnotifyCaFailed()", "}catch").contains("Watchdog.alertFlag(this)"))
        assertTrue("the watchdog's own CA notice too", flat.contains("if(d.alert)WatchdogRestart.caFailedAlert({StopAlert.showCaFailed(this)},Watchdog.caAlertFlag(this))"))
        assertTrue(wd.contains("funcaAlertFlag(ctx:Context):EpisodeFlag"))
        assertTrue("a successful start ends the episode", between(wd, "funarm(ctx:Context,", "fundisarm(").contains("putBoolean(CA_ALERTED,false)"))
    }
    // 8
    @Test fun aSystemStartWithAnArmedWatchdogDoesNotAlertAtOnce() {
        assertFalse(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true, fromBoot = false, systemStart = true))
        assertTrue("armed is needed: nothing is pending otherwise", StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = false, fromBoot = false, systemStart = true))
        assertTrue("a user start still alerts", StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true, fromBoot = false, systemStart = false))
    }
    @Test fun theServiceKnowsWhetherTheSystemStartedIt() {
        assertTrue(flat.contains("startedBySystem=StartPolicy.isSystemStart(intent?.action)"))
        assertTrue(between(flat, "privatefunlockdownStartAlert(", "privatefunfailStart(").contains("startedBySystem"))
    }
    // 16
    @Test fun noRetryAlarmAfterAStop() {
        assertNull(StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = true, noBrowser = false, stopRequested = true))
        assertNull(StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = true, noBrowser = true, stopRequested = true))
    }
    @Test fun failStartPassesTheReasonAndAStopAndDisarmsIfAStopCameMeanwhile() {
        val b = between(flat, "privatefunfailStart(", "privatefunensureProxy()")
        assertTrue(b.contains("StartFailPolicy.retryDelayMs(Watchdog.isArmed(this),fromWatchdog,fromBoot,noBrowser,stopRequested,startedBySystem)"))
        val s = b.indexOf("Watchdog.schedule(this,")
        assertTrue("after the schedule: a Stop that arrived meanwhile takes the alarm away", b.indexOf("if(stopRequested)Watchdog.disarm(this)", s) > s)
    }

    // sendData: a client window smaller than one MSS used to stall the flow for zeroWindowKillMs (5 min) although it had room
    @Test fun aWindowSmallerThanOneSegmentGetsASmallSegment() {
        assertEquals(1000, TcpUtil.fitLen(1400, 1000, 0))
        assertEquals("half a segment is enough to send (no waiting for 5 min)", 700, TcpUtil.fitLen(1400, 700, 0))
    }
    /* stress review: the first version floored the window to 1, so a zero window got a 1-byte segment, and every ACK of it (window still 0) a next one at RTT rate: a flood, and the peer drops data beyond its window while this bridge keeps no retransmit. Zero or a sliver of window: send nothing, wait for the window update (the kill timer stays the safety net). */
    @Test fun aZeroOrSliverWindowSendsNothing() {
        assertEquals(0, TcpUtil.fitLen(1400, 0, 0))
        assertEquals(0, TcpUtil.fitLen(1400, 1, 0))
        assertEquals("under half a segment: wait for the window to open (silly window)", 0, TcpUtil.fitLen(1400, 699, 0))
        assertEquals("a short tail still goes when the window holds it", 40, TcpUtil.fitLen(40, 65535, 0))
    }
    @Test fun sendDataDoesNotFloorTheWindow() {
        val tcp = read("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt", "app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt").filterNot { it.isWhitespace() }
        val b = between(tcp, "privatefunsendData(", "privatefunassembleHandshake")
        assertFalse(b.contains("maxOf(f.peerWnd,1)"))
        assertTrue(b.contains("valwin=f.peerWnd.toLong()"))
    }
    @Test fun roomNextToDataInFlightWaitsForTheAckInsteadOfSendingSlivers() {
        assertEquals(0, TcpUtil.fitLen(1400, 1000, 400))
        assertEquals(1400, TcpUtil.fitLen(1400, 65535, 1400))
        assertEquals(500, TcpUtil.fitLen(500, 1000, 0))
    }
    @Test fun sendDataUsesIt() {
        val tcp = read("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt", "app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt").filterNot { it.isWhitespace() }
        val b = between(tcp, "privatefunsendData(", "privatefunassembleHandshake")
        assertTrue(b.contains("TcpUtil.fitLen(want,win,inFlight)"))
        assertTrue(b.contains("o+=seg"))
    }
}
