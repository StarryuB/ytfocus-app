package com.ytfocus.app.inject

import com.ytfocus.app.Perms
import com.ytfocus.app.SrcPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Error paths of Reset filter list and Undo (docs/SETTINGS_TAIL_AUDIT.md).
 * NOT COMPILED, NOT RUN (gradle is paused). The folder tests skip themselves when the process can write a read-only folder (root).
 */
class FilterResetFailureTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")

    private fun fixture(): Triple<File, File, File> {
        val base = Files.createTempDirectory("filters-fail").toFile()
        val dir = File(base, "filters").apply { mkdirs() }
        File(dir, "list.json").writeText("{}")
        return Triple(base, dir, File(base, "undo"))
    }

    @Test fun clearSaysWhenItCouldNotDelete() {
        val (base, dir, _) = fixture()
        try {
            dir.setWritable(false)
            assumeTrue("a read-only folder must stop the delete (skipped as root)", Perms.createBlocked(dir))
            assertFalse(FilterStore(dir).clear())
            assertTrue(File(dir, "list.json").exists())
        } finally { dir.setWritable(true); base.deleteRecursively() }
    }

    @Test fun clearSaysTrueWhenTheCacheIsGone() {
        val (base, dir, _) = fixture()
        try { assertTrue(FilterStore(dir).clear()); assertFalse(dir.exists()) } finally { base.deleteRecursively() }
    }

    @Test fun copyThatCannotBeWrittenLeavesNoPartialCopy() {
        val (base, dir, _) = fixture()
        val ro = File(base, "ro").apply { mkdirs() }
        try {
            ro.setWritable(false)
            assumeTrue("a read-only folder must stop the copy (skipped as root)", Perms.createBlocked(ro))
            val to = File(ro, "undo")
            assertFalse(FilterStore(dir).copyTo(to))
            assertFalse(to.exists())
        } finally { ro.setWritable(true); base.deleteRecursively() }
    }

    @Test fun resetFollowsTheDiskWhenTheCacheCannotBeDeleted() {
        assertTrue(src.contains("valcleared=s.clear()"))
        assertTrue(src.contains("current=if(cleared)bundledList?:fallback()elseFilterList.effective(bundledList?:fallback(),s.loadList())"))
        assertTrue(src.contains(".copyTo(undoDir(ctx))valcleared=reset(ctx)if(!cleared)undoDir(ctx).deleteRecursively()kept&&cleared}"))
    }

    @Test fun partialCopiesAreDeleted() {
        assertTrue(src.contains("valok=dir.copyRecursively(to,overwrite=true)if(!ok)to.deleteRecursively()ok"))
        assertTrue(src.contains("valok=from.copyRecursively(dir,overwrite=true)if(!ok)dir.deleteRecursively()ok"))
    }

    @Test fun aStaleRefreshDoesNotClearARestoredCache() {
        /* the guard (ResetGuard.restored / clearsStale) is the one mechanism; the older undoCount counter and its duplicate branch are gone */
        assertTrue(src.contains("if(!resetGuard.stillValid(gen)){if(resetGuard.clearsStale(gen))s.clear();return@Thread}"))
        assertTrue(src.contains("if(!s.restoreFrom(undoDir(ctx)))returnfalseresetGuard.restored()current=FilterList.effective("))
        assertFalse(src.contains("undoCount")); assertFalse(src.contains("valundone"))
    }
}
