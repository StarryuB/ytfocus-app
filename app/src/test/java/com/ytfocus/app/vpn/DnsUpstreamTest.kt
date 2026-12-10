package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

class DnsUpstreamTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val q = byteArrayOf(1, 2, 0, 0)
    @Test fun firstServerAnswersAndNoFallback() {
        val tried = mutableListOf<String>()
        val r = DnsUpstream.resolve(q, listOf("a", "b")) { s, _ -> tried += s; byteArrayOf(9) }
        assertArrayEquals(byteArrayOf(9), r); assertEquals(listOf("a"), tried)
    }
    @Test fun blockedFirstServerFallsBackToSecond() {
        val tried = mutableListOf<String>()
        val r = DnsUpstream.resolve(q, listOf("8.8.8.8", "1.1.1.1")) { s, _ -> tried += s; if (s == "8.8.8.8") null else byteArrayOf(7) }
        assertArrayEquals(byteArrayOf(7), r); assertEquals(listOf("8.8.8.8", "1.1.1.1"), tried)
    }
    @Test fun allDownGivesNull() {
        assertNull(DnsUpstream.resolve(q, listOf("a", "b", "c")) { _, _ -> null })
    }
    @Test fun thrownErrorCountsAsFailure() {
        val r = DnsUpstream.resolve(q, listOf("a", "b")) { s, _ -> if (s == "a") throw java.io.IOException("x") else byteArrayOf(5) }
        assertArrayEquals(byteArrayOf(5), r)
    }
    @Test fun preferredServerIsRememberedAfterFallback() {
        val u = DnsUpstream(listOf("a", "b"))
        u.resolve(q) { s, _ -> if (s == "a") null else byteArrayOf(1) }
        val tried = mutableListOf<String>()
        u.resolve(q) { s, _ -> tried += s; byteArrayOf(1) }
        assertEquals("a dead server must not cost a timeout on every query", listOf("b"), tried)
    }
}
