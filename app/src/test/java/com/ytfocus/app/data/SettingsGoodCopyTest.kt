package com.ytfocus.app.data

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topic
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

/**
 * A damaged settings file comes back from "ytfocus_prefs.bak" (copied at open from a file that reads and is not empty) instead of starting empty.
 * NOT COMPILED, NOT RUN (gradle is paused). The same cases run against a node model in tools/settings-store-model-test.js.
 */
class SettingsGoodCopyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()
    @Before fun up() { dir = Files.createTempDirectory("ytf-goodcopy").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }
    private fun open(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }
    private fun bak() = File(dir, "ytfocus_prefs.bak")
    private suspend fun fill() { val a = open(); SettingsStore.setKeywords(a, "alpha\nbeta"); SettingsStore.setToggle(a, "hideShorts", false); SettingsStore.addTopic(a, Topic("Music", keywords = listOf("nhac", "lofi"))) }

    @Test fun aDamagedFileComesBackFromTheGoodCopy() = runBlocking {
        fill(); open().let { SettingsStore.configFlow(it).first() }          /* a second start copies the good file */
        assertTrue(bak().isFile)
        val bad = byteArrayOf(0) + "damaged".toByteArray(); file.writeBytes(bad)
        val ds = open()
        assertFalse(SettingsStore.configFlow(ds).first().hideShorts)
        assertEquals(listOf("alpha", "beta"), SettingsStore.rawKeywordsFlow(ds).first())
        assertEquals(listOf("Music"), SettingsStore.topicsFlow(ds).first().map { it.name })
        val kept = dir.listFiles().orEmpty().filter { it.name.startsWith("ytfocus_prefs.corrupt-") }
        assertEquals(1, kept.size); assertArrayEquals(bad, kept[0].readBytes())
    }

    @Test fun withoutAGoodCopyTheOldBehaviourStays() = runBlocking {
        file.writeBytes(byteArrayOf(0) + "damaged".toByteArray())
        assertEquals(Config(), SettingsStore.configFlow(open()).first())
        assertFalse(bak().exists())
    }

    @Test fun aDamagedGoodCopyIsNotUsed() = runBlocking {
        fill(); open().let { SettingsStore.configFlow(it).first() }
        bak().writeBytes(byteArrayOf(0) + "bad".toByteArray()); file.writeBytes(byteArrayOf(0) + "damaged".toByteArray())
        assertEquals(Config(), SettingsStore.configFlow(open()).first())
    }

    @Test fun aDamagedOrEmptyFileNeverReplacesTheGoodCopy() = runBlocking {
        fill(); open().let { SettingsStore.configFlow(it).first() }
        val good = bak().readBytes()
        file.writeBytes(ByteArray(0)); open().let { SettingsStore.configFlow(it).first() }
        assertArrayEquals(good, bak().readBytes())
        file.writeBytes(byteArrayOf(0) + "damaged".toByteArray()); open()
        assertArrayEquals(good, bak().readBytes())
    }

    @Test fun sourcePins() {
        val s = listOf(File("src/main/java/com/ytfocus/app/work/Settings.kt"), File("app/src/main/java/com/ytfocus/app/work/Settings.kt")).first { it.exists() }.readText().replace(Regex("\\s+"), " ")
        assertTrue(s.contains("keepCorruptCopy(file); restoreGood(file) ?: emptyPreferences()"))
        assertTrue(s.contains("keep: (File) -> Unit = ::keepGoodCopy"))   /* open() runs the good-copy step through this default, on a daemon thread */
        assertTrue(s.contains("Thread { try { keep(file) }"))
        assertTrue(s.contains("PreferencesSerializer.readFrom"))
        assertTrue(s.contains("f.source().buffer().use { androidx.datastore.preferences.core.PreferencesSerializer.readFrom(it) }"))
        assertTrue(s.contains("import okio.buffer") && s.contains("import okio.source"))
        assertFalse(s.contains("f.inputStream().use { androidx.datastore.preferences.core.PreferencesSerializer"))
    }
}
