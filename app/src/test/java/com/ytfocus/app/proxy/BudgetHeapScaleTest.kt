package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/** The shared body and tail budgets follow the heap (a fifth, a sixteenth), floors 8 MiB (bodies) and 4 MiB (tails), never above their LIMIT. NOT COMPILED, NOT RUN. */
class BudgetHeapScaleTest {
    @get:org.junit.Rule val proxyState = com.ytfocus.app.proxy.ProxyStateRule()   /* resets ProcessStateRule state and the relay budgets; also the deadline */
    private val MiB = 1024L * 1024
    @After fun reset() { HeapCap.resetForTest() }

    @Test fun onA128MiBHeapTheTwoBudgetsStayUnder40PercentOfIt() {
        HeapCap.maxMemory = { 128 * MiB }
        val sum = BodyBudget.limit() + TailBudget.limit()
        assertTrue("budgets ${sum / MiB} MiB over 40% of 128 MiB", sum <= 128 * MiB * 40 / 100)
    }

    @Test fun onA256MiBHeapAndUpNothingChanges() {
        for (h in listOf(256L, 512L, 1536L)) {
            HeapCap.maxMemory = { h * MiB }
            assertEquals(40 * MiB, BodyBudget.limit()); assertEquals(16 * MiB, TailBudget.limit())
        }
    }

    @Test fun floorsAre8MiBForBodies4MiBForTailsAndALoweredLimitIsKept() {
        HeapCap.maxMemory = { 16 * MiB }
        assertEquals(8 * MiB, BodyBudget.limit()); assertEquals(4 * MiB, TailBudget.limit())
        HeapCap.maxMemory = { 1536 * MiB }
        val old = BodyBudget.LIMIT
        try { BodyBudget.LIMIT = 100; assertEquals(100L, BodyBudget.limit()) } finally { BodyBudget.LIMIT = old }
    }

    @Test fun seededHeapsKeepTheBoundsAndAreMonotone() {
        var prev = 0L; var prevT = 0L
        for (h in 16L..2048L step 7) {
            HeapCap.maxMemory = { h * MiB }
            val b = BodyBudget.limit(); val t = TailBudget.limit()
            assertTrue(b in 8 * MiB..40 * MiB); assertTrue(t in 4 * MiB..16 * MiB)
            assertTrue("body limit must not shrink as the heap grows", b >= prev); prev = b
            assertTrue("tail limit must not shrink as the heap grows", t >= prevT); prevT = t
            if (h >= 64) assertTrue("h=$h", b + t <= maxOf(h * MiB * 40 / 100, 16 * MiB))
        }
    }

    @Test fun anExhaustedBudgetStillHasItsWay() {
        HeapCap.maxMemory = { 128 * MiB }
        BodyBudget.resetForTest(); HeapCap.maxMemory = { 128 * MiB }
        try {
            val one = BodyHold(); val two = BodyHold()
            assertTrue(one.take(BodyBudget.limit()))
            assertFalse("a second flow is refused at the heap-scaled limit", two.take(1))
            assertFalse(two.takeOrAlone(1)); assertEquals(1L, BodyBudget.skips.get())
        } finally { BodyBudget.resetForTest() }
    }
}
