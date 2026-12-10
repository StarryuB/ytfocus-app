package com.ytfocus.app.proxy

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.JsonFilter
import org.junit.rules.ExternalResource

/* Http1.relay reads FilterConfig.current (keywords, hide flags) and JsonFilter keeps an empty-streak counter. Both (and InjectEvidence.tracker) are process-wide: an inject test that
   leaves keywords set changes what every proxy test after it sees (JSON buffered and rewritten, br decoded). Each proxy test starts from the default
   config and leaves the default behind. */
class IsolatedFilterState : ExternalResource() {
    override fun before() { reset() }
    override fun after() { reset() }
    private fun reset() { FilterConfig.update(Config()); JsonFilter.resetEmptyStreak(); com.ytfocus.app.inject.InjectEvidence.tracker.reset() }
}
