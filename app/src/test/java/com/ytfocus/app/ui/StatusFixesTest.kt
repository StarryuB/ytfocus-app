package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/status-fixes. (1) Status must not say "nothing to report" before the certificate scan has finished (certInstalled null = not known yet).
 * (3) After "retry" on the filter-list row the row is judged again from the new result, not only on the next resume.
 * RED: statusNone and filtersBadAfter do not exist (compile error). NOT RUN (no gradle by instruction).
 */
class StatusFixesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun statusNoneIsFalseWhileTheCertScanIsPending() {
        assertFalse(statusNone(emptyList(), certInstalled = null))
    }
    @Test fun statusNoneIsTrueOnlyWhenKnownAndNothingToShow() {
        assertTrue(statusNone(emptyList(), certInstalled = true))
        assertTrue("known missing cert is a row, not none: the caller passes the row, so the list is not empty", statusNone(emptyList(), certInstalled = false))
        assertFalse(statusNone(listOf(Attn.NO_PAGES), certInstalled = true))
        assertFalse(statusNone(listOf(Attn.NO_PAGES), certInstalled = null))
    }
    @Test fun noCertRowWhileUnknown() {
        assertEquals(com.ytfocus.app.proxy.CaNote.NONE, com.ytfocus.app.proxy.caNote(null, Int.MAX_VALUE, false))
    }

    @Test fun refreshOkClearsTheFilterListRow() {
        assertFalse(filtersBadAfter(refreshOk = true, stillProblem = true))
        assertFalse(filtersBadAfter(refreshOk = true, stillProblem = false))
    }
    @Test fun failedRefreshKeepsTheRowOnlyWhileTheProblemRemains() {
        assertTrue(filtersBadAfter(refreshOk = false, stillProblem = true))
        assertFalse(filtersBadAfter(refreshOk = false, stillProblem = false))
    }
}
