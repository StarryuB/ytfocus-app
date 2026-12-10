package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class VersionedCacheTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun buildsOncePerVersion() {
        val c = VersionedCache(); val n = AtomicInteger()
        repeat(3) { assertEquals("a", c.get(1) { n.incrementAndGet(); "a" }) }
        assertEquals(1, n.get())
        assertEquals("b", c.get(2) { "b" })
    }

    @Test fun neverPairsNewVersionWithOldValue() {
        val c = VersionedCache(); val bad = AtomicInteger()
        val pool = Executors.newFixedThreadPool(8); val go = CountDownLatch(1)
        repeat(8) { t -> pool.execute {
            go.await(60, java.util.concurrent.TimeUnit.SECONDS)
            repeat(20000) { i -> val v = (i + t) % 5; if (c.get(v) { "v$v" } != "v$v") bad.incrementAndGet() }
        } }
        go.countDown(); pool.shutdown(); pool.awaitTermination(30, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(0, bad.get())
    }
}
