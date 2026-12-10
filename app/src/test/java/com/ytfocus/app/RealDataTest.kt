package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test

class RealDataTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun trueConditionNeverThrows() = RealData.require(true)
    @Test fun falseConditionIsAFailureOrASkipNeverASilentPass() {
        val r = try { RealData.require(false, "x"); "returned" } catch (e: AssertionError) { "fail" } catch (e: org.junit.AssumptionViolatedException) { "skip" }
        assertEquals(if (RealData.required) "fail" else "skip", r)
    }
}
