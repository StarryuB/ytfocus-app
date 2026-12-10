package com.ytfocus.app.proxy

import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** NOT COMPILED, NOT RUN. The "only holder is admitted" rule of BodyHold must be one atomic step. */
class RelayRaceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @org.junit.Before @org.junit.After fun resetBudget() = BodyBudget.resetForTest()

    @Test fun takeOrAloneDoesNotCheckThenForce() {
        /* pin: the check of the shared counter and the add must be one compare-and-set (BodyBudget.tryAcquireOrAlone), not inUse() followed by force() */
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt")
        val a = s.indexOf("internalclassBodyHold{"); assertTrue("BodyHold not found: renamed? update the pin, do not let it pass on the whole file", a >= 0)   /* test-reliability3: substringAfter/Before return the WHOLE text when a marker is missing, so the old assertFalse passed vacuously */
        val e = s.indexOf("privatevargated", a); assertTrue("end marker of BodyHold not found", e > a)
        val hold = s.substring(a, e)
        assertFalse("check-then-force is still there", hold.contains("BodyBudget.inUse()<=n"))
        assertTrue(hold.contains("BodyBudget.tryAcquireOrAlone("))
    }

    @Test fun sixFlowsAskingForABodyOverTheBudgetAtOnceAdmitOnlyOne() {
        /* stress, not deterministic: before the fix the window between inUse() and force() lets several flows through; after it exactly one is admitted while the others still hold nothing */
        val flows = RewriteGate.LIMIT
        val big = BodyBudget.LIMIT + 14L * 1024 * 1024   /* 54 MiB: only a lone flow gets it */
        repeat(200) {
            BodyBudget.resetForTest()
            val barrier = CyclicBarrier(flows)
            val done = CountDownLatch(flows)
            val release = CountDownLatch(1)
            val admitted = AtomicInteger()
            val holds = List(flows) { BodyHold() }
            /* test-reliability3: countDown in finally and bounded waits: a throwing growOrAlone used to leave the test waiting for the 120 s rule */
            val ts = holds.map { h -> Thread {
                try {
                    barrier.await(30, java.util.concurrent.TimeUnit.SECONDS)
                    if (h.growOrAlone(big)) admitted.incrementAndGet()
                } catch (_: Throwable) {
                } finally { done.countDown() }
                release.await(30, java.util.concurrent.TimeUnit.SECONDS)
            }.also { it.start() } }
            assertTrue("round $it: flows did not finish", done.await(30, java.util.concurrent.TimeUnit.SECONDS))
            val got = admitted.get(); val inUse = BodyBudget.inUse()
            release.countDown(); ts.forEach { it.join() }
            holds.forEach { it.all() }
            assertEquals("round $it: $got flows admitted, ${inUse / (1024 * 1024)} MiB in use", 1, got)
            assertEquals(big, inUse)
        }
        BodyBudget.resetForTest()
    }
}
