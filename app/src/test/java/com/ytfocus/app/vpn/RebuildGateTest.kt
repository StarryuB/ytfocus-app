package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RebuildGateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun firstChangeWaitsTheDebounce() = assertEquals(RebuildGate.DEBOUNCE_MS, RebuildGate.waitMs(null, 1_000_000L))
    @Test fun changeSoonAfterARebuildWaitsForTheMinimumGap() =
        assertEquals(RebuildGate.MIN_GAP_MS - 10_000L, RebuildGate.waitMs(990_000L, 1_000_000L))
    @Test fun changeJustAfterARebuildNeverWaitsLessThanTheDebounce() =
        assertEquals(RebuildGate.DEBOUNCE_MS, RebuildGate.waitMs(945_000L, 1_000_000L))
    @Test fun oldRebuildDoesNotDelayMore() = assertEquals(RebuildGate.DEBOUNCE_MS, RebuildGate.waitMs(0L, 1_000_000L))
    @Test fun restartIsMuchSoonerThanTheWatchdogMinute() =
        assertTrue(RebuildGate.RESTART_MS in 1_000L..10_000L)
    /* checkRebuild (poll and start paths) used to tear down on its own, without the watchdog-armed test: with the watchdog disarmed (user pressed Stop, or no browser) a link change stopped the filter and nothing restarted it. One path now: checkLinkChange, gated by RebuildGate.shouldTearDownOnLinkChange. */
    @Test fun checkRebuildHasNoTearDownOfItsOwn() {
        val s = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")
        val i = s.indexOf("privatefuncheckRebuild(){"); assertTrue("checkRebuild missing", i >= 0)
        val j = s.indexOf("/**", i).let { if (it < 0) s.length else it }
        val body = s.substring(i, j)
        assertTrue(body, body.contains("checkLinkChange()") && !body.contains("tearDown(") && !body.contains("Thread.sleep"))
        assertTrue(s.contains("if(!RebuildGate.shouldTearDownOnLinkChange(Watchdog.isArmed(this),establishedDualStack,latestLinkV4,stopRequested))return"))
        assertTrue(RebuildGate.shouldTearDownOnLinkChange(armed = true, established = true, now = false, stopRequested = false))
        assertTrue(!RebuildGate.shouldTearDownOnLinkChange(armed = false, established = true, now = false, stopRequested = false))
    }
    @Test fun serviceSourcePinsTheDebounceCalls() {
        val s = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")
        for (k in listOf("rebuildPending.compareAndSet(false,true)", "Thread.sleep(RebuildGate.waitMs(", "latestLinkV4",
            "Watchdog.schedule(this,RebuildGate.RESTART_MS)", "rebuildPending.set(false)"))
            assertTrue("missing $k", s.contains(k))
        assertTrue(!s.contains("thread(name=\"ytfocus-netchange\"){if(epoch.isCurrent(ep))tearDown()}"))
    }
}
