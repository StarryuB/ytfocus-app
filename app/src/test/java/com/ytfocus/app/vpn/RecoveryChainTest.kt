package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* lane/rc19-recover: the filter comes back by itself after a lost network, a Wi-Fi/cellular switch, airplane mode and
   Doze/power saving. Read against the tree at 61257665 the four paths were already right (default-network callback with
   onLost, per-network flow reset, rebuild only while the watchdog is armed, allow-while-idle alarm, backoff capped at
   10 minutes, auto-start on the next open after a force-stop); this file locks them.

   One real defect was found and fixed here: the rebuild debounce read the wall clock, so a clock set back stretched the
   "at most one rebuild a minute" gap into hours, the rebuild thread slept and the tun was never rebuilt for the new
   network (the Wi-Fi <-> 4G path that fixes the IP family). The debounce now reads elapsedRealtime and its wait is
   clamped to MIN_GAP_MS, so no clock can make it sleep longer than that. */
class RecoveryChainTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val svcText: String by lazy {
        listOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
            .map { File(it) }.first { it.isFile }.readText()
    }
    private val svc: String by lazy { svcText.filterNot { it.isWhitespace() } }

    /* ---- a lost network / airplane mode ------------------------------------------------------------ */

    @Test fun aLostNetworkResetsEveryFlowOfTheDeadNetwork() {
        val p = NetChange.plan(prev = 7L, now = null)
        assertTrue("pooled sockets", p.dropOrigins)
        assertTrue("dns", p.resetDns)
        assertTrue("udp", p.closeUdp)
        assertTrue("tcp", p.resetTcp)
        assertTrue("live sessions", p.resetProxyLive)
    }

    /** The tun stays up through a loss: the callback resets flows, it never stops the filter (a network change is not a Stop). */
    @Test fun theNetworkCallbackNeverStopsTheFilter() {
        val i = svc.indexOf("object:android.net.ConnectivityManager.NetworkCallback()")
        assertTrue("network callback missing", i >= 0)
        val j = svc.indexOf("cm.registerDefaultNetworkCallback(cb)", i)
        assertTrue("registration missing", j > i)
        val body = svc.substring(i, j)
        for (bad in listOf("tearDown(", "stopSelf(", "stopForeground(", "Watchdog.disarm(", "notifyStoppedIfUnexpected", "stopRequested=true", "isRunning.value=false"))
            assertFalse("the callback must not call $bad: a network change is not a stop", body.contains(bad))
        assertTrue("the loss path applies the plan", body.contains("applyNet(NetChange.plan(prev,null))"))
        assertTrue("the new network applies the plan", body.contains("applyNet(NetChange.plan(prev,curNet))"))
    }

    /** Airplane mode off: the flows were already reset on the loss, so the return only drops pools and DNS. */
    @Test fun comingBackOnlineNeedsNoSecondFlowReset() {
        val p = NetChange.plan(prev = null, now = 5L)
        assertTrue(p.dropOrigins && p.resetDns)
        assertFalse(p.closeUdp || p.resetTcp || p.resetProxyLive)
    }

    /* ---- Wi-Fi <-> cellular ------------------------------------------------------------------------ */

    @Test fun aSwitchResetsFlowsAndRebuildsOnlyWhenTheIpv4AnswerChanged() {
        val p = NetChange.plan(prev = 1L, now = 2L)
        assertTrue(p.closeUdp && p.resetTcp && p.resetProxyLive)
        assertFalse("same IPv4 answer: the tun stays", RebuildGate.shouldTearDownOnLinkChange(armed = true, established = true, now = true, stopRequested = false))
        assertTrue("4G without IPv4: rebuild", RebuildGate.shouldTearDownOnLinkChange(armed = true, established = true, now = false, stopRequested = false))
        assertFalse("disarmed: no rebuild, nothing would start the filter again", RebuildGate.shouldTearDownOnLinkChange(armed = false, established = true, now = false, stopRequested = false))
        assertFalse("a Stop under way: no rebuild", RebuildGate.shouldTearDownOnLinkChange(armed = true, established = true, now = false, stopRequested = true))
    }

    /** The rebuild wait is rate limited, and the limit is measured on a clock that cannot go backwards. */
    @Test fun theRebuildWaitIsBoundedAndReadsAMonotonicClock() {
        assertTrue(RebuildGate.waitMs(null, 1_000_000L) <= RebuildGate.MIN_GAP_MS)
        for (last in listOf(0L, 500_000L, 999_000L, 1_000_000L, 5_000_000L, 1_000_000L + 3_600_000L))
            assertTrue("last=$last", RebuildGate.waitMs(last, 1_000_000L) <= RebuildGate.MIN_GAP_MS)
        assertEquals("a clock set back an hour waits the one minute gap, not the hour",
            RebuildGate.MIN_GAP_MS, RebuildGate.waitMs(1_000_000L + 3_600_000L, 1_000_000L))
        assertEquals("both rebuild threads sleep on elapsedRealtime",
            2, Regex("Thread\\.sleep\\(RebuildGate\\.waitMs\\(lastRebuildAt, android\\.os\\.SystemClock\\.elapsedRealtime\\(\\)\\)\\)").findAll(svcText).count())
        assertEquals("and record it on the same clock",
            2, Regex("lastRebuildAt = android\\.os\\.SystemClock\\.elapsedRealtime\\(\\)").findAll(svcText).count())
        assertFalse("the debounce must not read the wall clock", svcText.contains("RebuildGate.waitMs(lastRebuildAt, System.currentTimeMillis())"))
    }

    /* ---- the tun was built while there was no network ---------------------------------------------- */

    /** A start after a kill while offline re-reads the live link, and checks it again once the watchdog is armed (only then may a rebuild tear down). */
    @Test fun aStartRereadsTheLiveLinkAndChecksItAgainAfterArming() {
        assertTrue(svc.contains("latestLinkV4=underlyingHasV4()"))
        val arm = svc.indexOf("Watchdog.arm(this,resetDown=")
        assertTrue("arm missing", arm > 0)
        assertTrue("checkRebuild must follow the arm", svc.indexOf("checkRebuild()", arm) > arm)
    }

    /* ---- Doze / power saving ------------------------------------------------------------------------ */

    /** A restart while the phone is idle is never a busy loop and never gives up: at least the 3 s restart, at most the 10 minute cap. */
    @Test fun aRestartInDozeIsNeverAFastLoopAndNeverGivesUp() {
        for (down in 0..15) {
            val d = CrashRestart.delayMs(armed = true, wasRunning = true, userStopped = false, consecutiveDown = down, lockdown = false)!!
            assertTrue("down=$down: $d is faster than the fixed restart", d >= RebuildGate.RESTART_MS)
            assertTrue("down=$down: $d is past the cap", d <= WatchdogBackoff.MAX_MS)
        }
        val running = WatchdogInterval.plan(running = true, armed = true, lockdown = false)!!
        assertEquals("a running filter only needs the slow tick", 5 * 60_000L, running.delayMs)
        assertTrue("exact, so a process killed in Doze is restarted at the next allowed slot", running.exact)
    }
}
