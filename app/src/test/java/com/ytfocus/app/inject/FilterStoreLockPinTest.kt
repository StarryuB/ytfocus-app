package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, FilterList.kt): FilterStore is used by the updater thread (Filters.refresh: save, markChecked, markSuccess, and clear when a
 * Reset ran meanwhile) and by the UI thread (Filters.reset: clear; resetKeepingCopy: copyTo; undoReset: restoreFrom). Nothing serializes them,
 * so a Reset or Undo can run in the middle of a save, and a restore can be torn by a save. Real interleaving, product gap, not a wrong test.
 * RED: FilterStore has one private lock object; save, markSuccess, markChecked, copyTo, restoreFrom and clear run inside synchronized on it.
 * The lock is only taken inside the store, so it is never held while the network is used (FilterUpdater.update calls the fetcher outside the store).
 * Expected at this commit: all 7 tests FAIL (no lock). NOT compiled, NOT run.
 */
class FilterStoreLockPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")
    private fun inLock(a: String, b: String, what: String) = assertTrue("$what must run inside synchronized(storeLock)", SrcPin.between(flat, a, b).contains("synchronized(storeLock)"))

    @Test fun oneLockObject() = assertTrue(SrcPin.between(flat, "classFilterStore(", "funloadList(").contains("privatevalstoreLock=Any()"))
    @Test fun saveIsLocked() = inLock("funsave(", "privatefuncleanTmp(", "save")
    @Test fun markSuccessIsLocked() = inLock("funmarkSuccess(", "funmarkChecked(", "markSuccess")
    @Test fun markCheckedIsLocked() = inLock("funmarkChecked(", "privatefunvalidEtag(", "markChecked")
    @Test fun copyToIsLocked() = inLock("funcopyTo(", "funrestoreFrom(", "copyTo")
    @Test fun restoreFromIsLocked() = inLock("funrestoreFrom(", "funclear(", "restoreFrom")
    @Test fun clearIsLocked() = inLock("funclear(", "funlastCheckedAt(", "clear")
    @Test fun noNetworkInsideTheStore() = assertFalse(SrcPin.between(flat, "classFilterStore(", "interfaceFilterFetcher").contains("fetcher.get("))
}
