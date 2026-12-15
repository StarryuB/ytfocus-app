package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ytfocus.app.inject.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Random

/**
 * lane/fuzz-prefs. A prefs file that cannot be parsed must not be thrown away silently: the app starts from defaults (already so) AND the original
 * bytes stay next to it as "ytfocus_prefs.corrupt-<ms>" (newest 3 kept) (decided by the owner via Main), so a user (or we) can still recover topics from it.
 * SYNTHETIC files. Written RED-first, NOT compiled, NOT run (gradle paused). Existing SettingsPersistenceTest / SettingsFuzzTest only check "no crash, defaults".
 * Oracle for byte-level damage: after open+read, if the file on disk changed, the corrupt original must exist as a backup, byte for byte; if the
 * damaged bytes still parsed (a cut on a field boundary is valid protobuf) no backup is required.
 */
class CorruptPrefsBackupTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()
    @Before fun up() { dir = Files.createTempDirectory("ytf-corrupt").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }
    private fun open(): DataStore<Preferences> {
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }
    private fun backups(): List<File> = dir.listFiles().orEmpty().filter { Regex("ytfocus_prefs\\.corrupt-\\d+").matches(it.name) }.sortedBy { it.name }

    @Test fun garbageFileIsKeptAsCorruptBackupAndDefaultsLoad() = runBlocking {
        val bad = byteArrayOf(0) + "this is not a protobuf file, it is a text note".toByteArray()   /* tag 0 is never valid; a plain letter first can end the message and parse as an empty file */
        file.writeBytes(bad)
        assertEquals(Config(), SettingsStore.configFlow(open()).first())
        val b = backups()
        assertEquals("exactly one backup expected, found " + dir.list()!!.toList(), 1, b.size)
        assertArrayEquals("backup must be the original bytes", bad, b[0].readBytes())
    }
    @Test fun randomBinaryFileIsKeptByteForByte() = runBlocking {
        val bad = ByteArray(300) { (it * 37 + 11).toByte() }
        file.writeBytes(bad)
        assertEquals(Config(), SettingsStore.configFlow(open()).first())
        assertEquals(1, backups().size); assertArrayEquals(bad, backups()[0].readBytes())
    }
    @Test fun settingsWrittenAfterTheRecoveryDoNotTouchTheBackup() = runBlocking {
        val bad = "garbage garbage garbage".toByteArray(); file.writeBytes(bad)
        val a = open(); SettingsStore.configFlow(a).first()
        SettingsStore.setToggle(a, "hideShorts", false); SettingsStore.setKeywords(a, "alpha")
        val again = open()
        assertFalse(SettingsStore.configFlow(again).first().hideShorts)
        assertEquals(listOf("alpha"), SettingsStore.rawKeywordsFlow(again).first())
        assertEquals(1, backups().size); assertArrayEquals(bad, backups()[0].readBytes())
    }
    @Test fun aSecondCorruptionKeepsBothOriginals() = runBlocking {
        val bad1 = "first damage first damage".toByteArray(); file.writeBytes(bad1)
        val a = open(); SettingsStore.configFlow(a).first(); SettingsStore.setKeywords(a, "x")
        Thread.sleep(5)
        val bad2 = "second damage, longer, different".toByteArray(); file.writeBytes(bad2)
        SettingsStore.configFlow(open()).first()
        val contents = backups().map { it.readBytes().toList() }
        assertTrue("first original lost: " + dir.list()!!.toList(), contents.contains(bad1.toList()))
        assertTrue("second original lost", contents.contains(bad2.toList()))
    }
    @Test fun everyTruncationOfARealFileEitherParsesOrLeavesABackup() = runBlocking {
        val a = open()
        SettingsStore.setKeywords(a, "alpha\nbeta"); SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("Music", keywords = listOf("nhac", "lofi")))
        val whole = file.readBytes(); assertTrue(whole.size > 20)
        var needed = 0
        for (cut in 1 until whole.size) {
            dir.listFiles()!!.forEach { it.delete() }
            val damaged = whole.copyOf(cut); file.writeBytes(damaged)
            SettingsStore.configFlow(open()).first()
            val now = file.readBytes()
            if (!now.contentEquals(damaged)) {
                needed++
                assertTrue("cut at $cut: file was replaced but no backup holds the original; found " + dir.list()!!.toList(), backups().any { it.readBytes().contentEquals(damaged) })
            }
        }
        assertTrue("no truncation was ever treated as corrupt, the oracle proved nothing", needed > 0)
    }
    @Test fun seededByteFlipsEitherParseOrLeaveABackup() = runBlocking {
        val a = open(); SettingsStore.setKeywords(a, "alpha"); SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("T", keywords = listOf("k")))
        val whole = file.readBytes(); val r = Random(20261207L)
        for (i in 0 until 300) {
            dir.listFiles()!!.forEach { it.delete() }
            val d = whole.copyOf(); repeat(1 + r.nextInt(4)) { d[r.nextInt(d.size)] = r.nextInt(256).toByte() }
            file.writeBytes(d)
            val cfg = try { SettingsStore.configFlow(open()).first() } catch (e: Throwable) { fail("case $i threw $e"); return@runBlocking }
            assertNotNull(cfg)
            val now = file.readBytes()
            if (!now.contentEquals(d)) assertTrue("case $i: replaced without a backup", backups().any { it.readBytes().contentEquals(d) })
        }
    }
    @Test fun aGoodFileIsNeverBackedUp() = runBlocking {
        val a = open(); SettingsStore.setKeywords(a, "alpha"); SettingsStore.configFlow(open()).first()
        assertEquals(0, backups().size)
    }
    @Test fun anEmptyFileNeedsNoBackup() = runBlocking {
        file.writeBytes(ByteArray(0)); assertEquals(Config(), SettingsStore.configFlow(open()).first()); assertEquals(0, backups().size)
    }
}
