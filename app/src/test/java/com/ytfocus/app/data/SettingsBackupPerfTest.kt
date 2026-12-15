package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ytfocus.app.Slow
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.KeywordText
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The settings a user can actually build, at their limits: 2000 keyword lines of 200 characters and
 * 100 topics of 200 keywords each. Export, read and apply are one tap each on the phone, so each has
 * a wall-clock bound (scaled by YTF_SLOW_FACTOR like every other bound in the suite). The numbers this
 * test prints are the ones the PR reports.
 */
class SettingsBackupPerfTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before fun up() { dir = Files.createTempDirectory("ytf-backup-perf").toFile() }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }

    private fun open(): DataStore<Preferences> =
        SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })

    /** What the app allows: the box's 2000 lines of 200 characters, and 100 topics of 200 keywords of 40 characters. */
    private fun worstCase(): BackupSettings {
        /* 2000 lines inside the box's own 256 KB budget: a state the app really stores, not one its clamp would cut */
        val keywords = KeywordText.clamp((1..KeywordText.MAX_LINES).joinToString("\n") { "$it" + "k".repeat(90) })
        val topics = (1..com.ytfocus.app.inject.Topics.MAX_TOPICS).map { i ->
            Topic("Topic $i", show = i % 2 == 0, enabled = i % 3 != 0,
                keywords = (1..200).map { "kw$i-$it-${"x".repeat(20)}" }, channels = listOf("Channel $i"), id = "t$i")
        }
        return BackupSettings(Config.TOGGLE_FIELDS.associateWith { Config.valueOf(Config(), it) }, keywords, topics, "vi", true)
    }

    @Test fun theLargestBackupExportsReadsAndAppliesWithinItsBound() = runBlocking {
        val s = worstCase()
        var t0 = System.nanoTime()
        val text = SettingsBackup.export(s, "2026-12-15T02:10:00Z", "1.48")
        val exportMs = (System.nanoTime() - t0) / 1_000_000
        println("backup perf: export ${exportMs}ms, ${text.length} chars (${text.toByteArray().size} bytes)")

        t0 = System.nanoTime()
        val read = SettingsBackup.read(text)
        val readMs = (System.nanoTime() - t0) / 1_000_000
        println("backup perf: read ${readMs}ms")
        assertTrue("the largest settings must read back, got $read", read is BackupRead.Ok)
        val back = (read as BackupRead.Ok).settings
        assertEquals("nothing is lost at the limits", s.toggles, back.toggles)
        assertEquals(s.keywords, back.keywords)
        assertEquals(s.topics.size, back.topics.size)
        assertEquals(s.topics[99].keywords, back.topics[99].keywords)

        val ds = open()
        t0 = System.nanoTime()
        assertTrue(SettingsStore.applyBackup(ds, back))
        val applyMs = (System.nanoTime() - t0) / 1_000_000
        println("backup perf: apply ${applyMs}ms")
        val stored = SettingsStore.snapshot(ds, "vi")!!
        assertEquals("the store holds what the file said", back.topics.size, stored.topics.size)
        assertEquals(back.keywords, stored.keywords)

        assertTrue("export ${exportMs}ms over ${Slow.ms(1500)}ms", exportMs < Slow.ms(1500))
        assertTrue("read ${readMs}ms over ${Slow.ms(1500)}ms", readMs < Slow.ms(1500))
        assertTrue("apply ${applyMs}ms over ${Slow.ms(3000)}ms", applyMs < Slow.ms(3000))
    }

    @Test fun aBackupNearTheSizeCapIsRefusedWithoutParsingIt() = runBlocking {
        val big = "x".repeat(SettingsBackup.MAX_BYTES + 1)
        val t0 = System.nanoTime()
        assertEquals(BackupProblem.TooLarge, (SettingsBackup.read(big) as BackupRead.Bad).problem)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("backup perf: refuse ${big.length} chars in ${ms}ms")
        assertTrue("the size check must come before the parse: ${ms}ms", ms < Slow.ms(200))
    }
}
