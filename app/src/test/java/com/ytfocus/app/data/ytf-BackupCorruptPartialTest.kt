package com.ytfocus.app.data

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** A copy that fails half way (full disk) must not leave its truncated file next to the settings, where it would count as one of the newest 3 backups. */
class BackupCorruptPartialTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun dirWithFile(): Pair<File, File> {
        val dir = Files.createTempDirectory("bcp").toFile()
        val f = File(dir, "ytfocus_prefs.preferences_pb"); f.writeText("damaged bytes")
        return dir to f
    }
    private val halfWrite: (File, File) -> Unit = { _, to -> to.writeText("dam"); throw IOException("No space left on device") }

    @Test fun aCopyThatFailsHalfWayLeavesNoTruncatedFile() {
        val (dir, f) = dirWithFile()
        assertNull(backupCorrupt(f, 1000L, halfWrite))
        assertEquals("only the damaged file itself", listOf(f.name), dir.list()!!.toList())
        assertEquals("the original is untouched", "damaged bytes", f.readText())
    }

    @Test fun aGoodBackupSurvivesALaterFailedOne() {
        val (dir, f) = dirWithFile()
        val good = backupCorrupt(f, 1000L)!!
        assertNull(backupCorrupt(f, 2000L, halfWrite))
        assertTrue(good.exists() && good.readText() == "damaged bytes")
        assertFalse(File(dir, "ytfocus_prefs.corrupt-2000").exists())
    }

    @Test fun aFailedCopyDoesNotPruneTheOlderBackups() {
        val (dir, f) = dirWithFile()
        for (t in listOf(1000L, 2000L, 3000L)) backupCorrupt(f, t)
        assertNull(backupCorrupt(f, 4000L, halfWrite))
        assertEquals(setOf("ytfocus_prefs.corrupt-1000", "ytfocus_prefs.corrupt-2000", "ytfocus_prefs.corrupt-3000"),
            dir.list()!!.filter { it.contains(".corrupt-") }.toSet())
    }

    @Test fun aWorkingCopyStillWorksWithTheDefault() {
        val (_, f) = dirWithFile()
        val c = backupCorrupt(f, 1000L)!!
        assertEquals("damaged bytes", c.readText())
    }
}
