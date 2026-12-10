package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* The relay keeps process-wide counters (BodyBudget, TailBudget, RewriteGate). One test that leaves a hold behind (an aborted relay, a thread still running
   when the test ends, a LIMIT not restored) makes every later relay test in the same JVM see a full budget: green alone, red in the suite.
   ProxyStateRule puts them back to their defaults before and after each test class that uses it. */
class ProxyStateRuleTest {
    @Test fun resetClearsLeakedHolds() {
        BodyBudget.force(10_000_000); TailBudget.force(5_000_000); RewriteGate.tryEnter(true)
        BodyBudget.LIMIT = 1; TailBudget.LIMIT = 1; RewriteGate.LIMIT = 0; RewriteGate.onEnter = { }
        ProxyStateRule.reset()
        assertEquals(0L, BodyBudget.inUse()); assertEquals(0L, TailBudget.inUse()); assertEquals(0, RewriteGate.running())
        assertEquals(40L * 1024 * 1024, BodyBudget.LIMIT); assertEquals(16L * 1024 * 1024, TailBudget.LIMIT); assertEquals(6, RewriteGate.LIMIT)
        assertNull(RewriteGate.onEnter)
    }
    @Test fun ruleResetsBeforeAndAfter() {
        BodyBudget.force(1)
        val r = ProxyStateRule()
        var inside = -1L
        r.apply(object : org.junit.runners.model.Statement() { override fun evaluate() { inside = BodyBudget.inUse(); BodyBudget.force(7) } },
            org.junit.runner.Description.EMPTY).evaluate()
        assertEquals(0L, inside)
        assertEquals(0L, BodyBudget.inUse())
    }
}
