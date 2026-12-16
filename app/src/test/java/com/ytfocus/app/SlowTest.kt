package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test

class SlowTest {
    @get:org.junit.Rule val testTimeout = TestTimeoutRule()
    @Test fun factorIsAtLeastOne() = assertTrue(Slow.factor >= 1.0)
    @Test fun msScalesWithTheFactor() = assertEquals((1000 * Slow.factor).toLong(), Slow.ms(1000))
    @Test fun waitUntilReturnsAsSoonAsTheConditionHolds() { var n = 0; assertTrue(Eventually.waitUntil(5_000) { ++n >= 3 }); assertEquals(3, n) }
    /* The window is Slow.ms(100) inside waitUntil, so the "not before the bound" side has to be measured against the
       same scaled number: a fixed 100 ms is met by a waitUntil that gives up at once, which is the bug this test exists
       for. The upper side is new: a waitUntil that never gives up must not pass either. */
    @Test fun waitUntilGivesUpAfterTheBound() {
        val t0 = System.currentTimeMillis(); assertFalse(Eventually.waitUntil(100) { false })
        val ms = System.currentTimeMillis() - t0
        assertTrue("gave up after $ms ms, before the bound ${Slow.ms(100)} ms: a waitUntil that returns at once would pass the old fixed check", ms >= Slow.ms(100))
        assertTrue("gave up after $ms ms, far past the bound ${Slow.ms(100)} ms", ms < Slow.ms(100) + Slow.ms(1_000))
    }
}
