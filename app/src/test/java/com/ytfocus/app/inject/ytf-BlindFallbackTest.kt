package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Critique R9: a ForgeFailed connection is passed through blind (fail-open). That must be counted and, with nothing rewritten, warn at once. */
class BlindFallbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun threeBlindFallbacksWithNothingRewrittenWarnAtOnce() {
        val t = InjectEvidence.Tracker()
        repeat(3) { t.blindFallback(1_000L) }
        assertTrue(t.snapshot(2_000L).warn)
    }
    @Test fun twoAreNotYetAWarning() {
        val t = InjectEvidence.Tracker(); repeat(2) { t.blindFallback(1_000L) }
        assertFalse(t.snapshot(2_000L).warn)
    }
    @Test fun aFilteredPageKeepsTheWarningOff() {
        val t = InjectEvidence.Tracker(); t.pageInjected(500L); repeat(5) { t.blindFallback(1_000L) }
        assertFalse("pages are being filtered: one blind host is not 'nothing filtered'", t.snapshot(2_000L).warn)
    }
    @Test fun resetForgetsThem() {
        val t = InjectEvidence.Tracker(); repeat(3) { t.blindFallback(1L) }; t.reset()
        assertFalse(t.snapshot(2L).warn)
    }
}
