package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, FilterList.kt Filters.refresh, undoReset, ResetGuard): Reset bumps the generation. A download already in flight then ends with
 * stillValid false and calls s.clear(). If the user pressed Undo in between, restoreFrom had put the old cache back, and that clear() deletes it
 * from disk (memory keeps the list, a restart falls back to the bundled one). Product bug (a late clear undoes the Undo), not a wrong test.
 * RED: ResetGuard.restored() records that the current generation was restored; ResetGuard.clearsStale(g) is true only when a Reset ran after g and
 * was not undone; undoReset calls restored() after restoreFrom succeeds; the stale branch of refresh clears only when clearsStale(gen).
 * No lock around the network: the guard lock is the existing short one. No new string.
 * Expected at this commit: all 4 FAIL (no restored(), no clearsStale()). NOT compiled, NOT run.
 */
class UndoCancelsStaleClearPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")

    @Test fun guardRemembersARestoreOfTheCurrentGeneration() {
        val g = SrcPin.between(flat, "internalclassResetGuard{", "funrunIfValid(")
        assertTrue(g.contains("funrestored()"))
        assertTrue(g.contains("undoneAt=gen"))
        assertTrue(g.contains("funclearsStale(g:Int)"))
        assertTrue("a Reset after g that was not undone", g.contains("gen!=g&&undoneAt!=gen"))
    }
    @Test fun undoResetMarksTheRestoreAfterItSucceeded() {
        val u = SrcPin.between(flat, "funundoReset(", "fundropUndoCopy(")
        assertTrue(u.contains("resetGuard.restored()"))
        assertTrue(u.indexOf("resetGuard.restored()") > u.indexOf("restoreFrom("))
    }
    @Test fun theStaleBranchClearsOnlyWhenTheResetWasNotUndone() {
        val r = SrcPin.between(flat, "if(!resetGuard.stillValid(gen)){", "return@Thread}")
        assertTrue(r.contains("if(resetGuard.clearsStale(gen))s.clear()"))
    }
    @Test fun aFailedRestoreDoesNotMarkIt() {
        val u = SrcPin.between(flat, "funundoReset(", "fundropUndoCopy(")
        assertTrue(u.contains("if(!s.restoreFrom(undoDir(ctx)))returnfalse"))
        assertFalse(u.substringBefore("if(!s.restoreFrom(undoDir(ctx)))returnfalse").contains("restored()"))
    }
}
