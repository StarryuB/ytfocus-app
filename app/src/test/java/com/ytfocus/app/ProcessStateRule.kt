package com.ytfocus.app

import com.ytfocus.app.data.resetStoreForTest
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.inject.JsonFilter
import com.ytfocus.app.proxy.CaTrustState
import com.ytfocus.app.proxy.Http1
import com.ytfocus.app.proxy.ProxyLog
import com.ytfocus.app.ui.HomeReads
import com.ytfocus.app.ui.SetupReads
import com.ytfocus.app.ui.TopicUndo
import com.ytfocus.app.proxy.TtfbLog
import com.ytfocus.app.vpn.EchWatch
import org.junit.rules.ExternalResource
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Test rule: the process-wide state that tests share inside one JVM (forkEvery 60 keeps many classes in one) goes back to its defaults before and after each test class that uses it.
 *  A test that leaves FilterConfig on a Show-only config, the JSON empty-streak counter high, a CA pause policy or the cached DataStore of an earlier Robolectric test
 *  changes what a later test sees: green alone, red in the suite (see ProcessStateRuleTest). Relay budgets are reset by ProxyStateRule, which calls this. */
class ProcessStateRule(private val timeoutSeconds: Long = TestTimeoutRule.DEFAULT_SECONDS) : ExternalResource() {
    override fun before() = reset()
    override fun after() = reset()
    /** Also puts the 120 s deadline on the test body (see TestTimeoutRule). The deadline is INSIDE before()/after(): after a timeout the test thread is still stuck, so reset() must run on the calling thread. */
    override fun apply(base: Statement, description: Description): Statement = super.apply(TestTimeoutRule(timeoutSeconds).apply(base, description), description)
    companion object {
        fun reset() {
            FilterConfig.update(Config())
            JsonFilter.resetEmptyStreak()
            InjectEvidence.tracker.reset()
            EchWatch.reset()
            TtfbLog.sink = null
            CaTrustState.policy = null
            ProxyLog.sink = null
            Http1.lastFailure = ""
            TopicUndo.clear()
            SetupReads.last = null
            HomeReads.last = HomeReads.Snapshot()
            resetStoreForTest()
        }
    }
}
