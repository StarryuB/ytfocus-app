package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

class TearDownGateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun secondCallerOfTheSameRunSkips() {
        val g = TearDownGate()
        assertTrue(g.begin())
        assertFalse("a second tearDown of the same run must not run again", g.begin())
        assertFalse(g.begin())
    }

    @Test fun rearmOpensTheNextRun() {
        val g = TearDownGate()
        assertTrue(g.begin()); g.rearm()
        assertTrue("after a new start the next tearDown must run", g.begin())
        assertFalse(g.begin())
    }

    @Test fun exactlyOneOfManyConcurrentCallersRuns() {
        repeat(50) {
            val g = TearDownGate(); val wins = AtomicInteger(); val go = CountDownLatch(1)
            val ts = List(8) { Thread { go.await(60, java.util.concurrent.TimeUnit.SECONDS); if (g.begin()) wins.incrementAndGet() } }
            ts.forEach { it.start() }; go.countDown(); ts.forEach { it.join(60_000) }
            assertEquals(1, wins.get())
        }
    }
}
