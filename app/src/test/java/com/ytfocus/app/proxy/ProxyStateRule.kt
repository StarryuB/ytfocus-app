package com.ytfocus.app.proxy

import org.junit.rules.ExternalResource
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Test rule: the relay's process-wide budgets and gate back to their defaults before and after the test (see ProxyStateRuleTest). */
class ProxyStateRule(private val timeoutSeconds: Long = com.ytfocus.app.TestTimeoutRule.DEFAULT_SECONDS) : ExternalResource() {
    override fun before() = reset()
    override fun after() = reset()
    override fun apply(base: Statement, description: Description): Statement = super.apply(com.ytfocus.app.TestTimeoutRule(timeoutSeconds).apply(base, description), description)
    companion object {
        fun reset() { BodyBudget.resetForTest(); TailBudget.resetForTest(); RewriteGate.resetForTest(); com.ytfocus.app.ProcessStateRule.reset() }
    }
}
