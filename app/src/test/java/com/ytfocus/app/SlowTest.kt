package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test

class SlowTest {
    @get:org.junit.Rule val testTimeout = TestTimeoutRule()
    @Test fun factorIsAtLeastOne() = assertTrue(Slow.factor >= 1.0)
    @Test fun msScalesWithTheFactor() = assertEquals((1000 * Slow.factor).toLong(), Slow.ms(1000))
    @Test fun waitUntilReturnsAsSoonAsTheConditionHolds() { var n = 0; assertTrue(Eventually.waitUntil(5_000) { ++n >= 3 }); assertEquals(3, n) }
    @Test fun waitUntilGivesUpAfterTheBound() { val t0 = System.currentTimeMillis(); assertFalse(Eventually.waitUntil(100) { false }); assertTrue(System.currentTimeMillis() - t0 >= 100) }
}
