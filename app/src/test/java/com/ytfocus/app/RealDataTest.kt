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

    /* a skip has to say why, and name both variables, so a reader is never left guessing whether the check ran */
    @Test fun aSkipPrintsTheReasonAndNamesBothVariables() {
        if (RealData.required) return   /* on the rig the absence is a failure, which the case above covers */
        val out = java.io.ByteArrayOutputStream()
        val old = System.out
        val r = try { System.setOut(java.io.PrintStream(out, true)); RealData.require(false, "x") } catch (e: org.junit.AssumptionViolatedException) { "skip" } finally { System.setOut(old) }
        val printed = out.toString()
        assertEquals("skip", r)
        assertTrue("names YTF_REAL2_DIR: $printed", printed.contains("YTF_REAL2_DIR"))
        assertTrue("names YTF_REQUIRE_REAL: $printed", printed.contains("YTF_REQUIRE_REAL"))
        assertTrue("says skipped, not passed: $printed", printed.contains("skipped, not passed"))
    }
}
