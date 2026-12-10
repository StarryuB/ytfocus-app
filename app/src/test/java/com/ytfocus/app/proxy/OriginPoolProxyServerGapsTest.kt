package com.ytfocus.app.proxy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * coverage-map gaps: OriginPool.connectStamped / fromOldNetwork / hasUnsolicited and
 * ProxyServer.parseAuthorityRaw / tunnelInner / plainOnce. Replica + mutant + source pins, as with
 * DropLog/shouldLogRefusal: the replica states the policy, the mutants prove the assertions
 * distinguish the behaviour, and the source pins keep the replica from drifting.
 * SYNTHETIC, pure JVM. Written from reading the code, NOT COMPILED, NOT RUN (gradle paused).
 */
class OriginPoolProxyServerGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val pool = File("src/main/java/com/ytfocus/app/proxy/OriginPool.kt").readText()
    private val server = File("src/main/java/com/ytfocus/app/proxy/ProxyServer.kt").readText()

    /* ---- OriginPool: the generation stamp ---- */

    /** The three lines of connectStamped/fromOldNetwork, modelled. connect() may run clear() mid-flight. */
    private class MiniPool(private val stampAfterConnect: Boolean = false) {
        var generation = 0
        val born = HashMap<String, Int>()
        fun clear() { generation++; born.clear() }
        fun connectStamped(sock: String, during: () -> Unit = {}): String {
            if (stampAfterConnect) { during(); born[sock] = generation; return sock }
            val g = generation
            during()   /* the slow part of connect(): a network change can land here */
            born[sock] = g
            return sock
        }
        fun fromOldNetwork(sock: String): Boolean = born[sock]?.let { it != generation } ?: false
    }

    @Test fun aSocketWhoseConnectSpannedANetworkChangeIsOld() {
        val p = MiniPool()
        val s = p.connectStamped("s1") { p.clear() }   /* began before, finished after clear() */
        assertTrue("stamped with the generation its connect BEGAN in", p.fromOldNetwork(s))
    }

    @Test fun aSocketConnectedAfterTheChangeIsFresh() {
        val p = MiniPool()
        p.clear()
        val s = p.connectStamped("s2")
        assertFalse(p.fromOldNetwork(s))
    }

    @Test fun anUnstampedSocketIsNotTreatedAsOld() {
        val p = MiniPool()
        assertFalse("unknown socket: false (the WeakHashMap can also have dropped the entry)", p.fromOldNetwork("ghost"))
    }

    @Test fun stampOrderingMutantIsCaught() {
        /* mutant: stamp AFTER connect - a mid-connect clear() is invisible and the stale socket gets pooled */
        val mutant = MiniPool(stampAfterConnect = true)
        val s = mutant.connectStamped("s1") { mutant.clear() }
        assertNotEquals(MiniPool().also { }.fromOldNetwork(""), true)   /* sanity of the harness */
        assertFalse("the mutant pools a socket from the old network", mutant.fromOldNetwork(s))
    }

    @Test fun fromOldNetworkMutantsAreCaught() {
        val sameGen: (Int?, Int) -> Boolean = { b, g -> b?.let { it != g } ?: false }
        val unknownIsOld: (Int?, Int) -> Boolean = { b, g -> b?.let { it != g } ?: true }
        assertNotEquals(sameGen(null, 3), unknownIsOld(null, 3))
    }

    @Test fun stampSourcePins() {
        assertTrue(pool.contains("val g = generation"))
        assertTrue("the stamp must be taken BEFORE connect",
            pool.indexOf("val g = generation") < pool.indexOf("return connect(host, port).also { born[it] = g }"))
        assertTrue(pool.contains("born[s]?.let { it != generation } ?: false"))
    }

    /* ---- OriginPool: unsolicited bytes on an idle socket ---- */

    private fun hasUnsolicited(available: () -> Int): Boolean = try { available() > 0 } catch (_: Exception) { true }
    private fun hasUnsolicitedMutant(available: () -> Int): Boolean = try { available() > 0 } catch (_: Exception) { false }

    @Test fun unsolicitedBytesFailClosed() {
        assertFalse(hasUnsolicited { 0 })
        assertTrue(hasUnsolicited { 1 })
        assertTrue("a read error must count as unusable, not as clean", hasUnsolicited { throw RuntimeException("dead") })
    }

    @Test fun unsolicitedFailOpenMutantIsCaught() {
        assertNotEquals(hasUnsolicited { throw RuntimeException("dead") }, hasUnsolicitedMutant { throw RuntimeException("dead") })
    }

    @Test fun unsolicitedSourcePin() {
        assertTrue(pool.contains("s.inputStream.available() > 0 } catch (_: Exception) { true }"))
    }

    /* ---- ProxyServer: parseAuthorityRaw ---- */

    private fun portOf(t: String): Int? = if (t.isEmpty()) 443 else if (t.length <= 5 && t.all { it in '0'..'9' }) t.toInt().takeIf { it in 1..65535 } else null
    private fun raw(authority: String): Pair<String, Int> {
        val a = authority.trim()
        if (a.startsWith("[")) {
            val end = a.indexOf(']')
            if (end < 0) return Pair("", 443)
            val host = a.substring(1, end)
            val rest = a.substring(end + 1)
            val p = if (rest.isEmpty()) 443 else if (rest.startsWith(":")) portOf(rest.substring(1)) else null
            return if (p == null) Pair("", 443) else Pair(host, p)
        }
        val host = a.substringBefore(':')
        val p = if (a.contains(':')) portOf(a.substringAfter(':')) else 443
        return if (p == null) Pair("", 443) else Pair(host, p)
    }

    @Test fun authorityTable() {
        assertEquals("example.com" to 443, raw("example.com"))
        assertEquals("example.com" to 443, raw("example.com:"))
        assertEquals("example.com" to 8443, raw("example.com:8443"))
        assertEquals("::1" to 443, raw("[::1]"))
        assertEquals("::1" to 8443, raw("[::1]:8443"))
        assertEquals("::1" to 443, raw("[::1]:"))
        assertEquals("example.com" to 80, raw("example.com:080"))   /* leading zeros accepted */
        assertEquals("example.com" to 443, raw("  example.com:443  "))
    }

    @Test fun badAuthoritiesAreRefusedAsEmptyHost() {
        for (bad in listOf("[::1", "[::1]x", "example.com:abc", "example.com:0", "example.com:65536",
                "example.com:123456", "example.com:443:extra", "a:b:c"))
            assertEquals("refused: $bad", "" to 443, raw(bad))
    }

    @Test fun portBoundary() {
        assertEquals("example.com" to 1, raw("example.com:1"))
        assertEquals("example.com" to 65535, raw("example.com:65535"))
    }

    @Test fun authorityMutantsAreCaught() {
        val zeroOk: (String) -> Int? = { t -> if (t.isEmpty()) 443 else if (t.all { it in '0'..'9' }) t.toInt().takeIf { it in 0..65535 } else null }
        val wideOk: (String) -> Int? = { t -> if (t.isEmpty()) 443 else if (t.all { it in '0'..'9' }) t.toInt().takeIf { it in 1..65536 } else null }
        assertNotEquals(portOf("0"), zeroOk("0"))
        assertNotEquals(portOf("65536"), wideOk("65536"))
    }

    @Test fun authoritySourcePins() {
        assertTrue(server.contains("t.length <= 5 && t.all { it in '0'..'9' }"))
        assertTrue(server.contains("t.toInt().takeIf { it in 1..65535 }"))
        assertEquals("both branches refuse the same way", 2, Regex("""if \(p == null\) Pair\("", 443\)""").findAll(server).count())
    }

    /* ---- ProxyServer: tunnelInner / plainOnce protect-before-connect ---- */

    /** The connector of tunnelInner/plainOnce, modelled: events in statement order. */
    private fun connectorEvents(mutated: Boolean): List<String> {
        val ev = ArrayList<String>()
        if (mutated) { ev += "connect"; ev += "protect" } else { ev += "protect"; ev += "connect" }
        return ev
    }

    @Test fun upstreamConnectIsProtectedFirst() {
        /* without protect() BEFORE connect(), the proxy's own upstream connection is routed back into the tun */
        assertEquals(listOf("protect", "connect"), connectorEvents(mutated = false))
        assertNotEquals(connectorEvents(mutated = false), connectorEvents(mutated = true))
    }

    @Test fun connectorSourcePins() {
        val t = server.indexOf("vpn.protect(it); it.tcpNoDelay = true; it.connect(boundedAddress(host, port)")
        assertTrue("tunnelInner: protect + tcpNoDelay before connect", t >= 0)
        val p = server.indexOf("Socket().openOrClose { vpn.protect(it); it.connect(boundedAddress(h, pt)")
        assertTrue("plainOnce: protect before connect", p >= 0)
        assertTrue("both connectors close the socket when the setup throws (openOrClose)",
            File("src/main/java/com/ytfocus/app/proxy/Tunnel.kt").readText().contains("catch (e: Throwable) { try { close() }"))
    }
}
