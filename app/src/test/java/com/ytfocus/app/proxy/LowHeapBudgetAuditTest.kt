package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test

/**
 * What the heap-scaled budgets are in the child JVMs of RelayLimitsTest (-Xmx64m, -Xmx96m) and on a 128 MiB phone heap. Pure arithmetic from Http1.kt. NOT COMPILED, NOT RUN.
 * Read of RelayLimitsTest: every low-heap child test asserts "no error", "every byte arrives" and "no budget left held"; none asserts that a page WAS rewritten under a 40 MiB budget, so a smaller budget only turns more bodies into streamed-untouched ones.
 */
class LowHeapBudgetAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    @After fun reset() { HeapCap.resetForTest() }

    @Test fun limitsInTheChildJvmsAndOnSmallPhones() {
        for (h in listOf(64L, 96L, 128L)) {
            HeapCap.maxMemory = { h * MiB }
            assertEquals("body limit at $h MiB", maxOf(8 * MiB, h * MiB / 5), BodyBudget.limit())
            assertEquals("tail limit at $h MiB", maxOf(4 * MiB, h * MiB / 16), TailBudget.limit())
        }
        HeapCap.maxMemory = { 64 * MiB }
        assertEquals("12.8 MiB at 64 MiB: an 8 x 3 MiB page set (9 x 3 = 27 MiB each) is mostly streamed untouched there", true, 9 * 3 * MiB > BodyBudget.limit())
    }

    @Test fun aLoneFlowIsStillServedWhateverTheHeap() {
        HeapCap.maxMemory = { 64 * MiB }
        BodyBudget.resetForTest(); HeapCap.maxMemory = { 64 * MiB }
        try {
            val h = BodyHold()
            assertTrue("one flow alone gets 27 MiB although the limit is 12.8 MiB", h.takeOrAlone(27 * MiB))
            h.all()
            assertEquals(0L, BodyBudget.inUse())
        } finally { BodyBudget.resetForTest() }
    }

    @Test fun theLowHeapChildTestsAssertDeliveryNotRewriting() {
        val src = java.io.File("src/test/java/com/ytfocus/app/proxy/RelayLimitsTest.kt").readText()
        for (name in listOf("fun tail6MbTimesEightStaysUnderTheSharedBudget", "fun fallbackPagesTimesEightStayUnderTheBodyBudget", "fun realDocTimesTwentyStaysUnderTheBudget")) {
            val i = src.indexOf(name); assertTrue(name, i > 0)
            val body = src.substring(i, minOf(src.length, i + 2500))
            assertTrue("$name keeps its delivery assertion", body.contains("errs.isEmpty()"))
        }
    }
}
