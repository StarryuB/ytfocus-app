package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topics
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
 * What a restore does to the stored settings: it replaces them (a toggle the file does not carry goes
 * back to its default, not to what was there), it writes everything in one transaction, and a reset
 * leaves a fresh install behind without touching the filter switch.
 */
class SettingsBackupApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before fun up() { dir = Files.createTempDirectory("ytf-backup").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }

    private fun open(name: String = "ytfocus_prefs.preferences_pb"): DataStore<Preferences> {
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(File(dir, name), CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }

    private fun backup(toggles: Map<String, Boolean> = emptyMap(), keywords: String = "", topics: List<com.ytfocus.app.inject.Topic> = emptyList(),
                       language: String? = null, wantOn: Boolean? = null) = BackupSettings(toggles, keywords, topics, language, wantOn)

    private val games = Topics.parse("""[{"name":"Games","show":false,"enabled":true,"keywords":["minecraft"],"channels":["TED"],"preset":"","id":"g1"}]""")!!

    @Test fun aBackupReplacesEveryStoredSetting() = runBlocking {
        val a = open()
        SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.setToggle(a, "hideInaptShelves", true)
        SettingsStore.setKeywords(a, "old\nwords")
        SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("Old", keywords = listOf("x"), id = "o1"))
        SettingsStore.setWantOn(a, false)

        assertTrue(SettingsStore.applyBackup(a, backup(mapOf("hideHome" to false), "new\nwords", games, "vi", true)))

        val c = SettingsStore.configFlow(a).first()
        assertFalse("the file's value", c.hideHome)
        assertTrue("a toggle the file does not carry goes back to its default, it does not stay", c.hideShorts)
        assertFalse("same for a toggle that was on", c.hideInaptShelves)
        assertEquals(listOf("new", "words", "minecraft"), c.keywords)
        assertEquals(listOf("Games"), SettingsStore.topicsFlow(a).first().map { it.name })
        assertEquals(listOf("TED"), c.hideChannels)
        assertEquals("the switch came with the file", true, SettingsStore.wantOn(a))
    }

    @Test fun aFileThatDoesNotSayTheSwitchLeavesTheStoredOne() = runBlocking {
        val a = open()
        SettingsStore.setWantOn(a, false)
        assertTrue(SettingsStore.applyBackup(a, backup(mapOf("hideHome" to false), "k", emptyList(), null, null)))
        assertEquals("a schema-1 or schema-2 file must not start or stop the filter", false, SettingsStore.wantOn(a))
    }

    @Test fun aResetLeavesAFreshInstallAndKeepsTheSwitch() = runBlocking {
        val a = open()
        SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.setKeywords(a, "abc")
        SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("Games", keywords = listOf("minecraft"), id = "g1"))
        SettingsStore.setWantOn(a, false)

        assertTrue(SettingsStore.resetSettings(a))

        assertEquals("every toggle is at its default", Config(), SettingsStore.configFlow(a).first())
        assertTrue(SettingsStore.rawKeywordsFlow(a).first().isEmpty())
        assertTrue(SettingsStore.topicsFlow(a).first().isEmpty())
        assertEquals("resetting the settings must not stop the filter", false, SettingsStore.wantOn(a))
    }

    @Test fun aResetOfAFreshInstallStillAnswersTrue() = runBlocking {
        val a = open()
        assertTrue(SettingsStore.resetSettings(a))
        assertEquals(Config(), SettingsStore.configFlow(a).first())
        assertEquals(null, SettingsStore.wantOn(a))
    }

    @Test fun theSnapshotReadsBackWhatWasStored() = runBlocking {
        val a = open()
        SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.setKeywords(a, "skibidi\n=game")
        SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("Games", keywords = listOf("minecraft"), id = "g1"))
        SettingsStore.setWantOn(a, true)
        val s = SettingsStore.snapshot(a, "vi")!!
        assertFalse(s.toggles["hideShorts"]!!)
        assertEquals("skibidi\n=game", s.keywords)
        assertEquals(listOf("Games"), s.topics.map { it.name })
        assertEquals("vi", s.language)
        assertEquals(true, s.wantOn)
    }

    @Test fun theRestoreWritesTheStoredFormatVersion() = runBlocking {
        val a = open()
        assertTrue(SettingsStore.applyBackup(a, backup(mapOf("hideHome" to false))))
        assertEquals(SettingsStore.STORED_SCHEMA, a.data.first()[SettingsStore.SCHEMA_KEY])
    }

    @Test fun anExportedFileBringsTheSameSettingsToAnotherInstall() = runBlocking {
        val a = open("a.preferences_pb")
        SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.setToggle(a, "redirectHomeToSubs", true)
        SettingsStore.setKeywords(a, "alpha\n=beta")
        SettingsStore.addTopic(a, com.ytfocus.app.inject.Topic("Study", show = true, keywords = listOf("lecture"), id = "s1"))
        SettingsStore.setWantOn(a, true)
        val text = SettingsBackup.export(SettingsStore.snapshot(a, "vi")!!, "2026-12-15T02:10:00Z", "1.48")
        /* read A before B opens: open() closes the previous store, and a closed store answers nothing */
        val configA = SettingsStore.configFlow(a).first()
        val topicsA = SettingsStore.topicsFlow(a).first()
        val wantA = SettingsStore.wantOn(a)

        val b = open("b.preferences_pb")
        val read = SettingsBackup.read(text)
        assertTrue("the file must read back: $read", read is BackupRead.Ok)
        assertTrue(SettingsStore.applyBackup(b, (read as BackupRead.Ok).settings))

        assertEquals("the two installs filter the same", configA, SettingsStore.configFlow(b).first())
        assertEquals(topicsA, SettingsStore.topicsFlow(b).first())
        assertEquals(wantA, SettingsStore.wantOn(b))
        assertEquals("the language travels with the file", "vi", SettingsBackup.read(text).let { (it as BackupRead.Ok).settings.language })
    }

    @Test fun aRestoreOverADamagedFileLeavesTheBackupsSettings() = runBlocking {
        file.writeBytes(byteArrayOf(0) + "not a preferences file".toByteArray())
        val a = open()
        assertEquals("the damaged file reads as defaults first", Config(), SettingsStore.configFlow(a).first())
        assertTrue(SettingsStore.applyBackup(a, backup(mapOf("hideShorts" to false), "from backup", games)))
        val b = open()
        assertFalse(SettingsStore.configFlow(b).first().hideShorts)
        assertEquals("the keyword box is the file's text; topic keywords are folded in only for the filter", listOf("from backup"), SettingsStore.rawKeywordsFlow(b).first())
        assertEquals(listOf("Games"), SettingsStore.topicsFlow(b).first().map { it.name })
        assertTrue("the damaged original is kept next to the file",
            dir.listFiles().orEmpty().any { it.name.startsWith("ytfocus_prefs.corrupt-") })
    }
}
