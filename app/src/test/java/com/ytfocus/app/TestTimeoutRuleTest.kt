package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement

/* TestTimeoutRule: a plain test that runs past the deadline fails with a timeout, a passing one passes, a failure keeps its own exception, and nesting runs the body once. */
class TestTimeoutRuleTest {
    private fun stmt(f: () -> Unit) = object : Statement() { override fun evaluate() { f() } }
    private val d = Description.createTestDescription(TestTimeoutRuleTest::class.java, "x")

    @Test fun aPassingTestPasses() { var n = 0; TestTimeoutRule(5).apply(stmt { n++ }, d).evaluate(); assertEquals(1, n) }
    @Test fun aStuckTestFailsWithATimeoutInsteadOfHanging() {
        val t0 = System.currentTimeMillis()
        try { TestTimeoutRule(1).apply(stmt { Thread.sleep(60_000) }, d).evaluate(); fail("no timeout") }
        catch (e: org.junit.runners.model.TestTimedOutException) { }
        assertTrue("took ${System.currentTimeMillis() - t0} ms", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(20_000))
    }
    @Test fun aFailureKeepsItsOwnException() {
        try { TestTimeoutRule(5).apply(stmt { throw IllegalStateException("boom") }, d).evaluate(); fail() } catch (e: IllegalStateException) { assertEquals("boom", e.message) }
    }
    @Test fun nestedUseRunsTheBodyOnce() {
        var n = 0
        val inner = TestTimeoutRule(5).apply(stmt { n++ }, d)
        TestTimeoutRule(5).apply(inner, d).evaluate()
        assertEquals(1, n)
    }
    @Test fun theFlagIsClearedAfterwards() {
        TestTimeoutRule(5).apply(stmt { }, d).evaluate()
        try { TestTimeoutRule(1).apply(stmt { Thread.sleep(60_000) }, d).evaluate(); fail("no timeout") } catch (e: org.junit.runners.model.TestTimedOutException) { }
    }
}
