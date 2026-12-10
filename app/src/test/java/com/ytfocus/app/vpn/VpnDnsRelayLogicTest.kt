package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * vpn/dns coverage: the two pieces of relay logic that live INLINE in YtVpnService and had no replica:
 * (1) the DNS failure log gate (first 5 failures, then every 100th) and (2) the TC fallback of
 * dnsQueryForTcp (a truncated UDP answer is retried over TCP, and kept when TCP also fails).
 * Replica + mutant style, as with DropLog/shouldLogRefusal: the replica states the policy, the source
 * pins keep the replica from drifting, and each mutant shows the assertions actually distinguish the
 * behaviour. SYNTHETIC, pure JVM. Written from reading the code, NOT COMPILED, NOT RUN (gradle paused).
 */
class VpnDnsRelayLogicTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText()

    /* ---- (1) the failure log gate ---- */

    private fun shouldLogDnsFail(n: Int) = n <= 5 || n % 100 == 0
    private fun mutantBoundary(n: Int) = n <= 4 || n % 100 == 0
    private fun mutantModulus(n: Int) = n <= 5 || n % 50 == 0
    private fun mutantLogAll(@Suppress("UNUSED_PARAMETER") n: Int) = true

    @Test fun logGateFirstFiveThenEveryHundredth() {
        for (n in 1..5) assertTrue("#$n must log", shouldLogDnsFail(n))
        for (n in 6..99) assertFalse("#$n must be silent", shouldLogDnsFail(n))
        for (n in listOf(100, 200, 300, 1000)) assertTrue("#$n must log", shouldLogDnsFail(n))
        for (n in listOf(101, 150, 999)) assertFalse("#$n must be silent", shouldLogDnsFail(n))
    }

    @Test fun logGateMutantsAreCaught() {
        assertNotEquals(shouldLogDnsFail(5), mutantBoundary(5))
        assertNotEquals(shouldLogDnsFail(50), mutantModulus(50))
        assertNotEquals(shouldLogDnsFail(6), mutantLogAll(6))
    }

    @Test fun logGateSourcePin() {
        assertTrue("the gate must stay exactly this expression",
            svc.contains("dnsFailCount <= 5 || dnsFailCount % 100 == 0"))
    }

    /* ---- (2) the TC fallback of dnsQueryForTcp ---- */

    private fun tcSet(r: ByteArray): Boolean = r.size >= 4 && (r[2].toInt() and 0x02) != 0
    private fun tcSetMutantWrongByte(r: ByteArray): Boolean = r.size >= 4 && (r[3].toInt() and 0x02) != 0

    /** The decision of dnsQueryForTcp: the UDP answer, retried over TCP when truncated, kept when TCP fails. */
    private fun relayForTcp(udp: ByteArray?, tcp: (ByteArray) -> ByteArray?): ByteArray? {
        val r = udp ?: return null
        if (!tcSet(r)) return r
        return tcp(r) ?: r
    }

    private fun answer(id: Int, flags: Int, vararg payload: Byte): ByteArray =
        byteArrayOf((id shr 8).toByte(), id.toByte(), (flags shr 8).toByte(), flags.toByte()) + payload

    @Test fun untruncatedAnswerIsNotRetriedOverTcp() {
        val a = answer(0x1234, 0x8180, 1, 2, 3, 4)
        assertEquals(a.toList(), relayForTcp(a) { error("TCP must not run") }!!.toList())
    }

    @Test fun truncatedAnswerIsReplacedByTheTcpAnswer() {
        val udp = answer(0x1234, 0x8180 or 0x0200, 9)   // TC set: flags byte 2 carries 0x02
        val tcp = answer(0x1234, 0x8180, *(1..40).map { it.toByte() }.toByteArray())
        assertEquals(tcp.toList(), relayForTcp(udp) { tcp }!!.toList())
    }

    @Test fun truncatedAnswerIsKeptWhenTcpAlsoFails() {
        val udp = answer(0x1234, 0x8180 or 0x0200, 9)
        assertEquals(udp.toList(), relayForTcp(udp) { null }!!.toList())
    }

    @Test fun noUdpAnswerStaysNull() {
        assertEquals(null, relayForTcp(null) { error("TCP must not run") })
    }

    @Test fun tcMutantsAreCaught() {
        val udp = answer(0x1234, 0x8180 or 0x0200, 9)
        assertTrue(tcSet(udp))
        assertFalse("a mutant reading byte 3 misses the TC bit", tcSetMutantWrongByte(udp))
        // the no-fallback mutant turns a kept truncated answer into a total failure:
        val noFallback: (ByteArray?, (ByteArray) -> ByteArray?) -> ByteArray? = mut@{ u, tcp ->
            val r = u ?: return@mut null
            if (!tcSet(r)) r else tcp(r)
        }
        assertNotEquals(relayForTcp(udp) { null }?.toList(), noFallback(udp) { null }?.toList())
    }

    @Test fun tcFallbackSourcePins() {
        assertTrue("the TC bit test must read flags byte 2", svc.contains("(r[2].toInt() and 0x02) == 0"))
        assertTrue("a failed TCP retry must keep the truncated UDP answer", svc.contains("?: r"))
    }
}
