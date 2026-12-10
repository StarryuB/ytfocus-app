package com.ytfocus.app.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Model of the service's link-change loop, one step per second, built from the real RebuildGate functions. */
class RebuildFlapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /** [events]: (second, link has IPv4 from then on). Returns the seconds at which the tun was torn down. */
    private fun run(events: List<Pair<Int, Boolean>>, startV4: Boolean, seconds: Int): List<Int> {
        var link = startV4
        var established = startV4
        var up = true
        var pendingAt: Int? = null
        var last: Long? = null
        var restartAt: Int? = null
        val teardowns = mutableListOf<Int>()
        for (t in 0..seconds) {
            events.filter { it.first == t }.forEach { link = it.second }
            if (restartAt == t) { up = true; established = link; restartAt = null }
            if (!up) continue
            val now = t * 1000L
            if (pendingAt == null && RebuildGate.shouldTearDownOnLinkChange(true, established, link, false))
                pendingAt = t + (RebuildGate.waitMs(last, now) / 1000).toInt()
            if (pendingAt == t) {
                pendingAt = null
                if (RebuildGate.shouldTearDownOnLinkChange(true, established, link, false)) {
                    teardowns += t; last = now; up = false; restartAt = t + (RebuildGate.RESTART_MS / 1000).toInt()
                }
            }
        }
        return teardowns
    }

    @Test fun threeFlapsInThirtySecondsCauseAtMostOneRebuild() {
        val flap = listOf(0 to false, 10 to true, 20 to false, 30 to true)
        val td = run(flap, startV4 = true, seconds = 30)
        assertTrue("teardowns in 30 s: $td", td.size <= 1)
    }
    @Test fun aLongFlapStaysUnderOneRebuildPerMinute() {
        val flap = (0 until 12).map { it * 10 to (it % 2 == 1) }
        val td = run(flap, startV4 = true, seconds = 120)
        for (i in 1 until td.size) assertTrue("gap ${td[i] - td[i - 1]} s between rebuilds $td", td[i] - td[i - 1] >= 60)
    }
    @Test fun aGlitchShorterThanTheDebounceCausesNoRebuild() =
        assertEquals(emptyList<Int>(), run(listOf(0 to false, 3 to true), startV4 = true, seconds = 30))
    @Test fun aRealChangeRebuildsAfterTheDebounce() =
        assertEquals(listOf(5), run(listOf(0 to false), startV4 = true, seconds = 30))
}
