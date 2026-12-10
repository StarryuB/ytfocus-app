package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class DnsBoundTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val q = byteArrayOf(1, 2, 0, 0)
    private class Clock { var now = 0L }

    private fun upstream(clock: Clock, system: List<String>, total: Long = 3000, per: Int = 1000, fixed: List<String> = listOf("8.8.8.8", "1.1.1.1")) =
        DnsUpstream(fixed, systemServers = { system }, totalMs = total, perServerMs = per, clock = { clock.now })

    @Test fun totalLookupTimeIsBounded() {
        val c = Clock(); val timeouts = mutableListOf<Int>(); val tried = mutableListOf<String>()
        val u = upstream(c, listOf("10.0.0.1", "10.0.0.2", "10.0.0.3"))
        val r = u.resolveTimed(q) { s, _, t -> tried += s; timeouts += t; c.now += t; null }
        assertNull(r)
        assertTrue("tried $tried", tried.size <= 3)
        assertTrue("timeouts $timeouts", timeouts.all { it <= 1000 })
        assertTrue(timeouts.sum() <= 3000)
    }
    @Test fun lastAttemptGetsOnlyWhatIsLeft() {
        val c = Clock(); val timeouts = mutableListOf<Int>()
        val u = upstream(c, listOf("10.0.0.1"), total = 2500)
        u.resolveTimed(q) { _, _, t -> timeouts += t; c.now += t; null }
        assertEquals(listOf(1000, 1000, 500), timeouts)
    }
    @Test fun fastFailuresDoNotUseUpTheBudget() {
        val c = Clock(); val tried = mutableListOf<String>()
        val u = upstream(c, listOf("10.0.0.1", "10.0.0.2"))
        u.resolveTimed(q) { s, _, _ -> tried += s; null }
        assertEquals(listOf("8.8.8.8", "1.1.1.1", "10.0.0.1", "10.0.0.2"), tried)
    }
    @Test fun answerFromTheSecondFixedServerBecomesPreferred() {
        val c = Clock(); val order = mutableListOf<String>()
        val u = upstream(c, emptyList())
        u.resolveTimed(q) { s, _, _ -> if (s == "1.1.1.1") byteArrayOf(9) else null }
        u.resolveTimed(q) { s, _, _ -> order += s; byteArrayOf(9) }
        assertEquals(listOf("1.1.1.1"), order)
    }
    @Test fun systemServersNotAskedWhenAFixedOneAnswers() {
        val c = Clock(); var asked = false
        val u = DnsUpstream(listOf("8.8.8.8"), systemServers = { asked = true; listOf("10.0.0.1") }, clock = { c.now })
        assertNotNull(u.resolveTimed(q) { _, _, _ -> byteArrayOf(1) }); assertFalse(asked)
    }
}
