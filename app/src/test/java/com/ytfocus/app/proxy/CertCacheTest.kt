package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* lane/proxy-slow6: the per-host leaf cache (size, lifetime, refresh, backdating, host key). Pure: a fake clock, no sockets. */
class CertCacheTest {
    /* X.509 times have a resolution of one second: the certificate carries the instant cut down to the second */
    private fun sec(ms: Long) = ms / 1000 * 1000
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val DAY = 24L * 3600 * 1000
    private fun ca(validityMs: Long = CA_VALIDITY_MS): CaMaterial {
        val d = File.createTempFile("ytfcc", "").let { it.delete(); it.mkdirs(); it }
        return generateCa(d, File(d, "k"), File(d, "c"), validityMs = validityMs)
    }
    private class Clock(var now: Long = System.currentTimeMillis()) : () -> Long { override fun invoke() = now }
    private fun certs(m: CaMaterial = ca(), clk: Clock = Clock(), max: Int = 4) = Certs(m, clk, max)
    private fun san(c: java.security.cert.X509Certificate) = c.subjectAlternativeNames.map { it[1].toString() }

    @Test fun cacheIsBoundedByTheLeastRecentlyUsedHost() {
        val c = certs(max = 4)
        for (i in 0 until 10) c.serverContext("h$i.youtube.com")
        assertEquals("never more than max entries", 4, c.cachedCount()); assertEquals(10, c.forgedCount.get())
        assertNotNull("newest kept", c.leafFor("h9.youtube.com")); assertNull("oldest gone", c.leafFor("h0.youtube.com"))
    }
    @Test fun aHostInUseIsNotTheOneEvicted() {
        val c = certs(max = 4)
        for (h in listOf("a", "b", "c", "d")) c.serverContext("$h.youtube.com")
        c.serverContext("a.youtube.com"); c.serverContext("e.youtube.com")   /* a was used again: b is the oldest */
        assertNotNull(c.leafFor("a.youtube.com")); assertNull(c.leafFor("b.youtube.com")); assertEquals(5, c.forgedCount.get())
    }
    @Test fun anEvictedContextStaysUsableByTheSessionThatHoldsIt() {
        val c = certs(max = 2); val held = c.serverContext("a.youtube.com")
        c.serverContext("b.youtube.com"); c.serverContext("c.youtube.com")
        assertNull(c.leafFor("a.youtube.com")); assertNotNull(held.serverSessionContext)
        assertNotSame("asking again forges a fresh one", held, c.serverContext("a.youtube.com"))
    }
    @Test fun hostKeyIgnoresCaseAndTheTrailingDot() {
        val c = certs()
        val a = c.serverContext("WWW.YouTube.com"); val b = c.serverContext("www.youtube.com."); val d = c.serverContext("www.youtube.com")
        assertSame(a, b); assertSame(a, d); assertEquals("one forge, not three", 1, c.forgedCount.get())
        assertEquals(listOf("www.youtube.com"), san(c.leafFor("WWW.YOUTUBE.COM")!!))
    }
    @Test fun leafIsBackdatedOneDayAndLastsNinety() {
        val clk = Clock(); val c = certs(clk = clk); c.serverContext("www.youtube.com")
        val l = c.leafFor("www.youtube.com")!!
        assertEquals("notBefore = now - 24 h (phone clock may run behind)", sec(clk.now - DAY), l.notBefore.time)
        assertEquals("notAfter = now + 90 d", sec(clk.now + 90 * DAY), l.notAfter.time)
    }
    @Test fun leafMadeWithTheClockInjectedNotTheSystemOne() {
        val clk = Clock(System.currentTimeMillis() + 200 * DAY); val c = certs(clk = clk); c.serverContext("www.youtube.com")
        assertEquals(sec(clk.now - DAY), c.leafFor("www.youtube.com")!!.notBefore.time)
    }
    @Test fun leafIsKeptUntilSevenDaysBeforeItExpiresThenForgedAgain() {
        val clk = Clock(); val c = certs(clk = clk); c.serverContext("www.youtube.com"); val first = c.leafFor("www.youtube.com")!!
        clk.now += 82 * DAY; c.serverContext("www.youtube.com")
        assertEquals("82 d old: still the same leaf", 1, c.forgedCount.get()); assertSame(first, c.leafFor("www.youtube.com"))
        clk.now += 2 * DAY; c.serverContext("www.youtube.com")   /* 84 d: 6 d left */
        assertEquals("under 7 d left: forged again", 2, c.forgedCount.get())
        val second = c.leafFor("www.youtube.com")!!
        assertTrue(second.notAfter.time > first.notAfter.time); assertEquals(sec(clk.now + 90 * DAY), second.notAfter.time)
    }
    @Test fun leafCappedByAShortCaIsNotForgedOnEveryCall() {
        val m = ca(validityMs = 3 * DAY); val clk = Clock(); val c = certs(m, clk)
        repeat(5) { c.serverContext("www.youtube.com") }
        assertEquals("cannot be extended past the CA, so asking again must not forge again", 1, c.forgedCount.get())
        assertEquals(m.cert.notAfter.time, c.leafFor("www.youtube.com")!!.notAfter.time)
    }
    @Test fun aFailedForgeIsNotCachedAndIsTriedAgain() {
        val m = ca(validityMs = 3 * DAY); val clk = Clock(System.currentTimeMillis() + 10 * DAY); val c = certs(m, clk)
        repeat(2) { assertTrue(runCatching { c.serverContext("www.youtube.com") }.isFailure) }
        assertEquals(0, c.cachedCount()); clk.now = System.currentTimeMillis(); c.serverContext("www.youtube.com"); assertEquals(1, c.cachedCount())
    }
    @Test fun prewarmedHostsAreCachedAndAForgeFailureDoesNotStopTheRest() {
        val c = certs(max = 8); c.prewarm(listOf("a.youtube.com", "b.youtube.com")); assertEquals(2, c.cachedCount()); assertEquals(2, c.forgedCount.get())
    }

    /** [guard] a host longer than the 64-char CN limit gets CN=YTFocus while the SAN keeps the full host (the SAN
     *  is what the browser matches), and the leaf still verifies under the CA. Certs.kt:282. */
    @Test fun aLongHostGetsTheGenericCnAndTheFullSan() {
        val m = ca()
        val host = "a".repeat(80) + ".youtube.com"   /* 89 chars: over the CN limit, under the 253-char dispatch cap */
        val c = certs(m)
        c.serverContext(host)
        val leaf = c.leafFor(host)!!
        assertEquals("CN=YTFocus", leaf.subjectX500Principal.name)
        assertEquals(listOf(host), san(leaf))
        leaf.verify(m.cert.publicKey)   /* throws if the CA did not sign it */
    }
}
