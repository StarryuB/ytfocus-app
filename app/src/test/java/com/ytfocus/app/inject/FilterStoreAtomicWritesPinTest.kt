package com.ytfocus.app.inject

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, FilterList.kt FilterStore): save() writes the list and signature through a temp file plus renameTo, but markSuccess, markChecked
 * and the etag write inside saveUnsafe call writeText on the final file. A crash or a full disk mid-write leaves a torn value. Readers cope
 * (0, or validEtag fails), so the cost is one extra check or a full 200 instead of a 304. Product gap (inconsistent write path), not a wrong test.
 * RED: one helper atomicWrite(file, text) writes a temp file in the same folder, renames it, deletes the temp on failure and catches
 * IOException and SecurityException like save(); the three small writes go through it. No file format changes.
 * Expected at this commit: all four tests FAIL (FilterStore has no atomicWrite). NOT compiled, NOT run.
 */
class FilterStoreAtomicWritesPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")

    @Test fun helperIsTmpPlusRenameWithCleanup() {
        val h = SrcPin.between(flat, "funatomicWrite(", "funsave(")
        assertTrue("same-folder temp file", h.contains(".tmp"))
        assertTrue("temp renamed onto the target", h.contains("renameTo(f)"))
        assertTrue("temp removed on failure", h.contains(".delete()"))
        assertTrue("IOException caught, temp cleaned and the failure rethrown", h.contains("catch(e:java.io.IOException){t.delete();throwe}"))
        assertTrue("SecurityException caught, temp cleaned and the failure rethrown", h.contains("catch(e:SecurityException){t.delete();throwe}"))
    }
    @Test fun markSuccessGoesThroughTheHelper() {
        val m = SrcPin.between(flat, "funmarkSuccess(", "funmarkChecked(")
        assertTrue(m.contains("atomicWrite("))
        assertFalse("no direct writeText", m.contains("writeText("))
    }
    @Test fun markCheckedGoesThroughTheHelper() {
        val m = SrcPin.between(flat, "funmarkChecked(", "privatefunvalidEtag(")
        assertTrue(m.contains("atomicWrite("))
        assertFalse("no direct writeText", m.contains("writeText("))
    }
    @Test fun etagWriteGoesThroughTheHelper() {
        val s = SrcPin.between(flat, "privatefunsaveUnsafe(", "}}interfaceFilterFetcher")
        assertTrue(s.contains("atomicWrite(etagFile"))
        assertFalse("no direct etag writeText", s.contains("etagFile.writeText("))
    }
}
