package com.ytfocus.app

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaTrustState
import com.ytfocus.app.proxy.TtfbLog
import com.ytfocus.app.vpn.EchWatch
import org.junit.Assert.*
import org.junit.Test

/* Process-wide state shared by every test of one JVM: FilterConfig.current, the JSON empty-streak counter, the evidence tracker, EchWatch counters,
   the TtfbLog sink, the CA pause policy and the cached app DataStore. ProcessStateRule puts them back before and after each class that uses it. */
class ProcessStateRuleTest {
    @Test fun resetClearsLeakedState() {
        FilterConfig.update(Config(keywords = listOf("x"), showKeywords = listOf("kotlin")))
        InjectEvidence.tracker.pageInjected(1L)
        EchWatch.observe(true, "example.com", true)
        TtfbLog.sink = { }
        com.ytfocus.app.proxy.ProxyLog.sink = { }
        com.ytfocus.app.proxy.Http1.lastFailure = "leak"
        com.ytfocus.app.ui.SetupReads.last = com.ytfocus.app.ui.SetupReads.Snap(true, true, true)
        com.ytfocus.app.ui.HomeReads.last = com.ytfocus.app.ui.HomeReads.Snapshot(down = 3)
        com.ytfocus.app.ui.TopicUndo.push(com.ytfocus.app.inject.Topic("t"), 0, 1L)
        ProcessStateRule.reset()
        assertNull(com.ytfocus.app.proxy.ProxyLog.sink); assertEquals("", com.ytfocus.app.proxy.Http1.lastFailure)
        assertNull(com.ytfocus.app.ui.SetupReads.last); assertEquals(com.ytfocus.app.ui.HomeReads.Snapshot(), com.ytfocus.app.ui.HomeReads.last)
        assertNull(com.ytfocus.app.ui.TopicUndo.peek(2L))
        assertEquals(Config(), FilterConfig.current)
        assertEquals(0, EchWatch.count)
        assertNull(TtfbLog.sink)
        assertNull(CaTrustState.policy)
    }
    @Test fun ruleResetsBeforeAndAfter() {
        FilterConfig.update(Config(keywords = listOf("leak")))
        var inside: Config? = null
        ProcessStateRule().apply(object : org.junit.runners.model.Statement() { override fun evaluate() { inside = FilterConfig.current; FilterConfig.update(Config(keywords = listOf("again"))) } },
            org.junit.runner.Description.EMPTY).evaluate()
        assertEquals(Config(), inside)
        assertEquals(Config(), FilterConfig.current)
    }
}
