package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.concurrent.thread

/** The CONNECT tunnel and the plain-HTTP fallback resolved names inside InetSocketAddress(host, port): no deadline. boundedAddress is the one place that does it with BoundedDns. */
class BoundedAddressTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val lo = InetAddress.getByName("127.0.0.1")

    @Test fun aLookupThatNeverReturnsIsCutAtItsTimeout() {
        val t0 = System.currentTimeMillis()
        try { boundedAddress("slow.test", 443, 400) { Thread.sleep(6_000); arrayOf(lo) }; fail("must time out") } catch (e: SocketTimeoutException) { }
        assertTrue("cut at about 400 ms, took ${System.currentTimeMillis() - t0}", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(2_500))
    }

    @Test fun fastLiteralAndFailingLookups_regression() {
        assertEquals(8443, boundedAddress("127.0.0.1", 8443).port)
        val a = boundedAddress("fast.test", 443, 1_000) { arrayOf(lo) }
        assertEquals("127.0.0.1", a.address.hostAddress); assertEquals(443, a.port)
        try { boundedAddress("nx.test", 443, 1_000) { throw UnknownHostException(it) }; fail() } catch (e: UnknownHostException) { }
    }

    @Test fun aFifthConcurrentLookupFailsAtOnceInsteadOfQueueing() {
        val started = java.util.concurrent.CountDownLatch(4)
        val ts = (1..4).map { thread(isDaemon = true) { try { boundedAddress("busy$it.test", 443, 4_000) { started.countDown(); Thread.sleep(3_000); arrayOf(lo) } } catch (_: Exception) {} } }
        assertTrue(started.await(com.ytfocus.app.Slow.ms(3_000), java.util.concurrent.TimeUnit.MILLISECONDS))
        val t0 = System.currentTimeMillis()
        try { boundedAddress("fifth.test", 443, 4_000) { Thread.sleep(3_000); arrayOf(lo) }; fail("the 5th lookup must be refused while 4 run") } catch (e: UnknownHostException) { }
        assertTrue("refused at once, took ${System.currentTimeMillis() - t0}", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(1_000))
        ts.forEach { it.join(com.ytfocus.app.Slow.ms(6_000)) }
    }

    /** [guard, DECISION] boundedAddress — the CONNECT tunnel and the plain-HTTP fallback — still resolves ONE
     *  address: BoundedDns.resolve is resolveAll().first(). The MITM pool (the path every YouTube request takes) is
     *  the one that walks the resolver order, up to 3 addresses in one connect budget (OriginPool.connectAny,
     *  OriginAddressFallbackTest). So this pin covers the two paths that were not changed, and a future change to
     *  either of them has to say which. Recorded in docs/DNS_EDGES.md. */
    @Test fun onlyTheFirstResolvedAddressIsTried() {
        val a1 = InetAddress.getByName("127.0.0.1"); val a2 = InetAddress.getByName("127.0.0.2")
        val r = boundedAddress("multi.test", 443, 1_000) { arrayOf(a1, a2) }
        assertEquals("127.0.0.1", r.address.hostAddress)
    }
}
