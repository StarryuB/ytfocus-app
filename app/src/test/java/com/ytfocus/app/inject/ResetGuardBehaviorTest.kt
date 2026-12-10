package com.ytfocus.app.inject

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ResetGuard semantics, run for real: a job that started at generation g may clear the cache on
 *  its way out only when a Reset ran after it AND that Reset was not undone since. The source pins
 *  in UndoCancelsStaleClearPinTest pin only that the declarations and the guard expression exist;
 *  these tests catch a restored() that records nothing and a clearsStale() that lies.
 *  NOT COMPILED here; the coordinator builds and runs it. */
class ResetGuardBehaviorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun aResetAfterTheJobStartedAllowsTheStaleClear() {
        val g = ResetGuard(); val snap = g.snapshot()
        g.invalidate()
        assertTrue(g.clearsStale(snap))
    }

    @Test fun anUndoneResetCancelsTheStaleClear() {
        val g = ResetGuard(); val snap = g.snapshot()
        g.invalidate(); g.restored()
        assertFalse(g.clearsStale(snap))
    }

    @Test fun aLaterResetReEnablesTheStaleClear() {
        val g = ResetGuard(); val snap = g.snapshot()
        g.invalidate(); g.restored(); g.invalidate()
        assertTrue(g.clearsStale(snap))
    }

    @Test fun runIfValidAppliesOnlyOnTheCurrentGeneration() {
        val g = ResetGuard(); val snap = g.snapshot()
        var ran = 0
        assertTrue(g.runIfValid(snap) { ran++ })
        g.invalidate()
        assertFalse(g.runIfValid(snap) { ran++ })
        assertTrue(ran == 1)
    }
}
