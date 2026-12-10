package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source pins for two holes in the Status and Home numbers (docs/STATUS_SCREEN_AUDIT.md):
 * the ECH and Wi-Fi proxy rows must only be built while the filter runs (their counts are zeroed at the next start, so after Stop they still hold the last run),
 * and "Last one N minutes ago" must never be negative (the wall clock can move back).
 * NOT COMPILED, NOT RUN (gradle is paused). It fails on purpose until HomeScreen.kt is fixed.
 */
class StatusStaleRowsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun home() = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")

    @Test fun homeAttentionGetsProxyAndEchOnlyWhileRunning() {
        val s = home()
        assertTrue(s.contains("attentionSet(caState,lockdownOff,notices,bg,isRunning&&proxyHits>0,isRunning&&echHits>0,filtersBad)"))
        assertTrue(!s.contains("bg,proxyHits>0,echHits>0)"))
    }

    @Test fun statusAttentionGetsProxyAndEchOnlyWhileRunning() {
        val s = home()
        assertTrue(s.contains("attentionSet(caState,lockdownOff,notices,bg,running&&proxyHits>0,running&&ech>0,filtersBad)"))
        assertTrue(!s.contains("bg,proxyHits>0,ech>0,filtersBad)"))
    }

    @Test fun minutesAgoIsFlooredAtZeroInBothPlaces() {
        val s = home()
        val floored = "maxOf(0,((System.currentTimeMillis()-ev.lastPageAt)/60_000L).toInt())"
        val any = "(System.currentTimeMillis()-ev.lastPageAt)/60_000L"
        assertEquals(2, s.split(any).size - 1)
        assertEquals(2, s.split(floored).size - 1)
    }
}
