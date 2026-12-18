package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement

/* TestTimeoutRule: a plain test that runs past the deadline fails with a timeout, a passing one passes, a failure keeps its own exception, and nesting runs the body once. */
class TestTimeoutRuleTest {
    private fun stmt(f: () -> Unit) = object : Statement() { override fun evaluate() { f() } }
    private val d = Description.createTestDescription(TestTimeoutRuleTest::class.java, "x")

    /* A deadline that reports but does not stop the body leaves a thread holding the socket, the lock or the worker after
       every test has finished: the suite then hangs with nothing red. The body here sleeps far past the deadline, so only an
       interrupt can end it; the test passes when the thread is gone shortly after the timeout. */
    @Test fun aStuckTestIsInterruptedAtTheDeadlineSoItsThreadDoesNotOutliveTheRun() {
        var worker: Thread? = null
        try {
            TestTimeoutRule(1).apply(stmt { worker = Thread.currentThread(); Thread.sleep(60_000) }, d).evaluate()
            fail("no timeout")
        } catch (e: org.junit.runners.model.TestTimedOutException) { }
        val w = worker
        assertNotNull("the body ran", w)
        val end = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(3_000)
        while (w!!.isAlive && System.currentTimeMillis() < end) Thread.sleep(20)
        assertFalse("the body thread must be interrupted at the deadline, not left sleeping: ${w.state}", w.isAlive)
    }

    @Test fun aPassingTestPasses() { var n = 0; TestTimeoutRule(5).apply(stmt { n++ }, d).evaluate(); assertEquals(1, n) }
    @Test fun aStuckTestFailsWithATimeoutInsteadOfHanging() {
        val t0 = System.currentTimeMillis()
        /* the body only has to outlive the 1 s deadline; 5 s instead of 60 s keeps a broken rule from stalling the suite for a minute */
        try { TestTimeoutRule(1).apply(stmt { Thread.sleep(5_000) }, d).evaluate(); fail("no timeout") }
        catch (e: org.junit.runners.model.TestTimedOutException) { }
        assertTrue("took ${System.currentTimeMillis() - t0} ms, a 1 s deadline must not take 5 s", System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(5_000))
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
        try { TestTimeoutRule(1).apply(stmt { Thread.sleep(5_000) }, d).evaluate(); fail("no timeout") } catch (e: org.junit.runners.model.TestTimedOutException) { }
    }
}
