package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test

/**
 * The pending/debounced helpers of ImeCommit that ImeCommitTest does not exercise: pendingAfterWrite,
 * pendingAfterFlush, unsavedOnLeave. Plain JVM (generics only, no TextFieldValue). NOT COMPILED, NOT RUN (gradle is paused).
 */
class ImePendingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun aWriteClearsThePendingTextOnlyWhenNothingNewerArrived() {
        assertNull(ImeCommit.pendingAfterWrite("alpha", "alpha"))
        assertEquals("beta", ImeCommit.pendingAfterWrite("beta", "alpha"))
    }

    @Test fun aFlushDropsAnyPendingText() {
        /* the flush writes the latest text, so the older pending one must not be written after it */
        assertNull(ImeCommit.pendingAfterFlush<String>())
        assertNull(ImeCommit.pendingAfterFlush<Int>())
    }

    @Test fun leavingThePageWritesTheLatestTextOnlyWhenItDiffersFromTheStoredOne() {
        assertEquals("new", ImeCommit.unsavedOnLeave("new", "stored"))
        assertNull(ImeCommit.unsavedOnLeave("same", "same"))
    }
}
