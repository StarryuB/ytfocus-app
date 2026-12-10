package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class DnsSystemFallbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val q = byteArrayOf(1, 2, 0, 0)
    @Test fun bothFixedServersDownFallsBackToTheSystemResolver() {
        val tried = mutableListOf<String>()
        val u = DnsUpstream(listOf("8.8.8.8", "1.1.1.1"), systemServers = { listOf("192.168.1.1") })
        val r = u.resolve(q) { s, _ -> tried += s; if (s == "192.168.1.1") byteArrayOf(4) else null }
        assertArrayEquals(byteArrayOf(4), r)
        assertEquals(listOf("8.8.8.8", "1.1.1.1", "192.168.1.1"), tried)
    }
    @Test fun systemResolverIsNotAskedWhileAFixedServerAnswers() {
        var asked = false
        val u = DnsUpstream(listOf("8.8.8.8", "1.1.1.1"), systemServers = { asked = true; listOf("10.0.0.1") })
        u.resolve(q) { _, _ -> byteArrayOf(1) }
        assertFalse(asked)
    }
    @Test fun systemResolverThatIsAlsoAFixedServerIsNotRetried() {
        val tried = mutableListOf<String>()
        val u = DnsUpstream(listOf("8.8.8.8"), systemServers = { listOf("8.8.8.8", "10.0.0.1") })
        u.resolve(q) { s, _ -> tried += s; null }
        assertEquals(listOf("8.8.8.8", "10.0.0.1"), tried)
    }
    @Test fun nothingAnswersGivesNull() {
        assertNull(DnsUpstream(listOf("a"), systemServers = { listOf("b") }).resolve(q) { _, _ -> null })
    }
}
