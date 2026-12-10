package com.ytfocus.app

import com.ytfocus.app.proxy.ProxyStateRule
import com.ytfocus.app.proxy.TtfbLog
import org.junit.Assert.*
import org.junit.Test
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.junit.runners.model.TestTimedOutException

/**
 * After a test times out its thread is still stuck, so the state reset in after() must run on the calling thread, outside the deadline.
 * Synthetic: 1 s deadline, the body dirties a process-wide value (TtfbLog.sink) and then hangs. With the deadline OUTSIDE before/after (6008e66)
 * after() lives in the stuck thread and never runs, so the sink stays set: RED there. Written, NOT run (gradle paused).
 */
class ResetAfterTimeoutTest {
    private val d = Description.createTestDescription(ResetAfterTimeoutTest::class.java, "x")
    private fun hang(rule: TestRule) {
        val body = object : Statement() { override fun evaluate() { TtfbLog.sink = { }; Thread.sleep(60_000) } }
        TtfbLog.sink = null
        try { rule.apply(body, d).evaluate(); fail("no timeout") } catch (_: TestTimedOutException) {}
    }

    @Test fun processStateRuleResetsAfterATimeout() { try { hang(ProcessStateRule(1)); assertNull("after() did not run", TtfbLog.sink) } finally { TtfbLog.sink = null } }
    @Test fun proxyStateRuleResetsAfterATimeout() { try { hang(ProxyStateRule(1)); assertNull("after() did not run", TtfbLog.sink) } finally { TtfbLog.sink = null } }
    @Test fun aNormalRunStillResetsAndRunsOnce() {
        var n = 0
        ProcessStateRule(5).apply(object : Statement() { override fun evaluate() { n++; TtfbLog.sink = { } } }, d).evaluate()
        assertEquals(1, n); assertNull(TtfbLog.sink)
    }
}
