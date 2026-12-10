package com.ytfocus.app.data

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/* A new build opens the preferences file an older build wrote: what the user set is read back as it was, what is missing takes the default,
   nothing in the file is rewritten by reading. "Old file" = written through the same DataStore with the old key names and the old topics JSON (no "preset" field).
   Synthetic, not copied from a real 1.18 install. Written without a run. */
class UpgradeFromOldInstallTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val oldTopics = """[{"name":"Games","show":false,"enabled":true,"keywords":["minecraft","=roblox"],"channels":["TED"]},{"name":"Study","show":true,"enabled":false,"keywords":["lecture"],"channels":[]}]"""

    private var nowStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>? = null   /* the one live store on the file: a second open() on it throws "multiple DataStores active" */

    /** Writes an old-shaped file, closes that store (the old process ends), and returns a config read through a NEW store on the same file. */
    private fun upgrade(write: suspend (androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) -> Unit, check: suspend (File, Config) -> Unit) = runBlocking {
        val dir = Files.createTempDirectory("ytf-up").toFile(); val file = File(dir, "p.preferences_pb")
        val s1 = CoroutineScope(SupervisorJob() + Dispatchers.IO); val s2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val old = SettingsStore.open(file, s1); write(old); old.data.first(); s1.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin()   /* the old store must be closed before the new one opens */
            /* DataStore frees the file's "active" mark when the old scope's completion handlers run, which can be a moment after join() returns: a new store opened in that gap
               throws "multiple DataStores active" on its first read. Retry with a fresh scope until the file is free (bounded: 5 s). */
            var now: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>? = null; var cfg: Config? = null; var last: Throwable? = null
            var scope = s2; var tries = 0
            while (cfg == null && tries++ < 100) {
                scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                val ds = SettingsStore.open(file, scope)
                try { ds.data.first(); cfg = SettingsStore.configFlow(ds).first(); now = ds }   /* probe with the raw flow: configFlow/topicsFlow swallow the exception and read as empty defaults */
                catch (e: IllegalStateException) { last = e; scope.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin(); kotlinx.coroutines.delay(50) }
            }
            if (cfg == null) throw AssertionError("the old store never released the file: $last")
            nowStore = now
            try { check(file, cfg) } finally { scope.cancel() }
        } finally { s1.cancel(); s2.cancel(); dir.deleteRecursively() }
    }

    @Test fun oldTogglesKeywordsAndTopicsComeBack() = upgrade({ ds ->
        ds.edit {
            it[booleanPreferencesKey("hideShorts")] = false
            it[booleanPreferencesKey("hideHome")] = false
            it[booleanPreferencesKey("hideComments")] = true
            it[booleanPreferencesKey("hideChat")] = false
            it[SettingsStore.KEYWORDS] = "skibidi\n=game\n^review"
            it[SettingsStore.TOPICS] = oldTopics
        }
    }) { _, c ->
        assertFalse(c.hideShorts); assertFalse(c.hideHome); assertTrue(c.hideComments); assertFalse(c.hideChat)
        assertTrue(c.keywords.containsAll(listOf("skibidi", "=game", "^review")))
        assertTrue("hide topic keywords are folded in", c.keywords.containsAll(listOf("minecraft", "=roblox")))
        assertEquals(listOf("TED"), c.hideChannels)
        assertTrue("the disabled show topic adds nothing", c.showKeywords.isEmpty() && c.showChannels.isEmpty())
    }

    @Test fun oldTopicsWithoutPresetAndTheirOrderAreKept() = upgrade({ ds -> ds.edit { it[SettingsStore.TOPICS] = oldTopics } }) { file, _ ->
        val t = SettingsStore.topicsFlow(nowStore!!).first()
        assertEquals(listOf("Games", "Study"), t.map { it.name })
        assertEquals(listOf(false, true), t.map { it.show }); assertEquals(listOf(true, false), t.map { it.enabled })
        assertTrue("no preset id in an old topic", t.all { it.preset == "" })
        assertEquals(listOf("minecraft", "=roblox"), t[0].keywords)
    }

    @Test fun keysThatAnOldFileLacksTakeTheDefault() = upgrade({ ds -> ds.edit { it[booleanPreferencesKey("hideShorts")] = false } }) { _, c ->
        for (f in Config.TOGGLE_FIELDS) if (f != "hideShorts")
            assertEquals("default for $f", Config.valueOf(Config(), f), Config.valueOf(c, f))
        assertFalse(c.hideInaptShelves)
    }

    /* There is no migration of the old hideInapt value into hideInaptShelves in the code: hideInapt keeps its own key and meaning, the shelves switch starts at its default (off).
       This pins that, so a change (a migration, or a rename of the stored key) has to be a decision. */
    @Test fun oldHideInaptKeepsItsOwnKeyAndDoesNotTurnOnTheShelves() {
        for (stored in listOf(true, false)) upgrade({ ds -> ds.edit { it[booleanPreferencesKey("hideInapt")] = stored } }) { _, c ->
            assertEquals(stored, c.hideInapt)
            assertFalse("shelves stay at their default", c.hideInaptShelves)
        }
    }

    @Test fun aValueOfTheWrongTypeReadsAsDefault() = upgrade({ ds ->
        ds.edit { it[stringPreferencesKey("hideShorts")] = "false"; it[booleanPreferencesKey("hideHome")] = false }
    }) { _, c ->
        assertEquals(Config.valueOf(Config(), "hideShorts"), c.hideShorts)
        assertFalse(c.hideHome)
    }

    @Test fun keysOfRemovedTogglesAreIgnored() = upgrade({ ds ->
        ds.edit { it[booleanPreferencesKey("hideSomethingFromV1")] = true; it[booleanPreferencesKey("hideComments")] = false }
    }) { _, c ->
        assertFalse(c.hideComments)
        assertEquals(Config.TOGGLE_FIELDS.size, Config.TOGGLE_FIELDS.toSet().size)
        assertFalse("hideSomethingFromV1" in Config.TOGGLE_FIELDS)
    }

    @Test fun anOldKeywordBoxOverTheNewLimitIsCutOnReadAndKeptOnDisk() = upgrade({ ds ->
        ds.edit { it[SettingsStore.KEYWORDS] = (0 until 3000).joinToString("\n") { "k$it" } }
    }) { file, c ->
        assertEquals(2000, c.keywords.size)
        val stored = nowStore!!.data.first()[SettingsStore.KEYWORDS]!!
        assertEquals("reading does not rewrite the stored text", 3000, stored.split("\n").size)
    }

    @Test fun readingAnOldFileDoesNotChangeItsBytes() {
        var before = ByteArray(0)
        upgrade({ ds -> ds.edit { it[SettingsStore.KEYWORDS] = "a\nb"; it[SettingsStore.TOPICS] = oldTopics; it[booleanPreferencesKey("hideHome")] = false } }) { file, _ ->
            assertTrue(file.length() > 0)
            before = file.readBytes()
            nowStore!!.data.first()
            assertArrayEquals(before, file.readBytes())
        }
    }

    @Test fun topicsHoldingUnreadableTextAreNotOverwrittenByAnEdit() = upgrade({ ds -> ds.edit { it[SettingsStore.TOPICS] = "not json {" } }) { file, _ ->
        val ds = nowStore!!
        assertEquals(-1, SettingsStore.addTopic(ds, com.ytfocus.app.inject.Topic("New")))
        assertEquals("not json {", ds.data.first()[SettingsStore.TOPICS])
        assertTrue(Topics.fromJson("not json {").isEmpty())
    }
}
