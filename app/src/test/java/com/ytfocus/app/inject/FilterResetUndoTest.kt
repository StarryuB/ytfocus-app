package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** Reset filter list can be undone: the cache folder is copied aside first and put back byte for byte. */
class FilterResetUndoTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun snapshot(d: File): Map<String, String> =
        d.walkTopDown().filter { it.isFile }.associate { it.relativeTo(d).path to it.readText() }

    private fun fixture(): Pair<File, File> {
        val base = Files.createTempDirectory("filters-undo").toFile()
        val dir = File(base, "filters").apply { mkdirs() }
        File(dir, "list.json").writeText("{\"v\":1}"); File(dir, "list.sig").writeText("sig"); File(dir, "etag").writeText("abc")
        File(dir, "sub").apply { mkdirs() }.let { File(it, "prev.json").writeText("{}") }
        return dir to File(base, "undo")
    }

    @Test fun copyThenClearThenRestoreGivesTheSameFiles() {
        val (dir, undo) = fixture()
        val before = snapshot(dir)
        val store = FilterStore(dir)
        assertTrue(store.copyTo(undo))
        store.clear()
        assertFalse(dir.exists() && dir.walkTopDown().any { it.isFile })
        assertTrue(store.restoreFrom(undo))
        assertEquals(before, snapshot(dir))
    }

    @Test fun nothingToCopyMeansNoUndo() {
        val base = Files.createTempDirectory("filters-undo2").toFile()
        val store = FilterStore(File(base, "filters"))
        assertFalse(store.copyTo(File(base, "undo")))
        assertFalse(store.restoreFrom(File(base, "undo")))
    }

    @Test fun anOlderCopyIsReplacedNotMerged() {
        val (dir, undo) = fixture()
        undo.mkdirs(); File(undo, "stale.json").writeText("old")
        val store = FilterStore(dir)
        assertTrue(store.copyTo(undo))
        assertFalse(File(undo, "stale.json").exists())
    }

    @Test fun aSecondCopyWithAnEmptyCacheKeepsTheFirstCopy() {
        val (dir, undo) = fixture()
        val store = FilterStore(dir)
        assertTrue(store.copyTo(undo)); store.clear()
        assertFalse(store.copyTo(undo))
        assertTrue(undo.walkTopDown().any { it.isFile })
        assertTrue(store.restoreFrom(undo))
    }
}
