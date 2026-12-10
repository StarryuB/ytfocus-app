package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** A second SettingsStore.open on the same file is a process restart: what the user set must still be there. */
class SettingsPersistenceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before fun up() { dir = Files.createTempDirectory("ytf-settings").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }

    /** Opens the file as a fresh process would, on its own scope so closing it does not touch other opens. */
    private fun open(): DataStore<Preferences> {
        // One DataStore per file at a time, so the previous "process" is stopped (and joined) first.
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }

    /** The key names as of v1.14 (and 1.13: same). They are the stored format, so this list only ever grows. */
    private val keysSince113 = listOf(
        "hideHome", "hideSidebar", "hideRecommended", "hideChat", "hidePlaylist",
        "hideFundraiser", "hideEndscreen", "hideEndcards", "hideShorts", "hideComments",
        "hideMixes", "hideMerch", "hideVideoInfo", "hideHeader", "hideNotifications",
        "hideInapt", "hideExplore", "hideMoreFromYouTube", "hideSubscriptions",
        "disableAutoplay", "disableAnnotations", "filterComments", "showOnChannels"
    )

    @Test fun storedKeyNamesNeverChange() {
        assertTrue("a stored toggle key was renamed or removed", Config.TOGGLE_FIELDS.containsAll(keysSince113))
        for (f in Config.TOGGLE_FIELDS) {
            val flipped = Config.with(Config(), f, !Config.valueOf(Config(), f))
            assertNotEquals("field $f is not wired in Config.with/valueOf", Config(), flipped)
        }
    }

    @Test fun everyToggleSurvivesRestart() = runBlocking {
        val a = open()
        for (f in Config.TOGGLE_FIELDS) SettingsStore.setToggle(a, f, !Config.valueOf(Config(), f))
        val b = open()
        val c = SettingsStore.configFlow(b).first()
        for (f in Config.TOGGLE_FIELDS) assertEquals("toggle $f", !Config.valueOf(Config(), f), Config.valueOf(c, f))
    }

    @Test fun keywordsAndTopicsSurviveRestart() = runBlocking {
        val a = open()
        SettingsStore.setKeywords(a, "  minecraft \n=asmr\n\n^nhạc  ")
        SettingsStore.addTopic(a, Topic("Study", true, true, listOf("lecture"), listOf("MIT")))
        SettingsStore.addTopic(a, Topic("Games", false, false, listOf("gta")))
        val b = open()
        assertEquals(listOf("minecraft", "=asmr", "^nhạc"), SettingsStore.rawKeywordsFlow(b).first())
        val t = SettingsStore.topicsFlow(b).first()
        assertEquals(listOf("Study", "Games"), t.map { it.name })
        assertEquals(listOf("MIT"), t[0].channels)
        assertFalse(t[1].enabled)
        val c = SettingsStore.configFlow(b).first()
        assertEquals(listOf("minecraft", "=asmr", "^nhạc"), c.keywords)
        assertEquals(listOf("lecture"), c.showKeywords)
    }

    @Test fun fileFromV113KeepsSettingsAndDefaultsNewKeys() = runBlocking {
        // Written the way 1.13 wrote it: no showOnChannels key, a topic JSON without "preset".
        val a = open()
        a.edit {
            for (f in keysSince113.filter { it != "showOnChannels" }) it[booleanPreferencesKey(f)] = f != "hideShorts"
            it[stringPreferencesKey("keywords")] = "foo\nbar"
            it[stringPreferencesKey("topics")] = """[{"name":"Old","show":true,"enabled":true,"keywords":["x"],"channels":[]}]"""
        }
        val b = open()
        val c = SettingsStore.configFlow(b).first()
        assertFalse(c.hideShorts); assertTrue(c.hideHome)
        assertFalse("new key defaults to its Config default", c.showOnChannels)
        assertEquals(listOf("foo", "bar"), c.keywords)
        assertEquals(listOf("x"), c.showKeywords)
        assertEquals("", SettingsStore.topicsFlow(b).first()[0].preset)
    }

    @Test fun unknownKeysFromANewerVersionSurviveEdits() = runBlocking {
        val a = open()
        a.edit { it[stringPreferencesKey("from_1_15")] = "keep"; it[booleanPreferencesKey("future_toggle")] = true }
        SettingsStore.setToggle(open(), "hideHome", false)
        val p = open().data.first()
        assertEquals("keep", p[stringPreferencesKey("from_1_15")])
        assertEquals(true, p[booleanPreferencesKey("future_toggle")])
    }

    @Test fun parallelEditsAllLand() = runBlocking {
        val a = open()
        (0 until 40).map { i -> async(Dispatchers.IO) { SettingsStore.addTopic(a, Topic("T$i")) } }.awaitAll()
        SettingsStore.setKeywords(a, "k")
        val t = SettingsStore.topicsFlow(open()).first()
        assertEquals((0 until 40).map { "T$it" }.toSet(), t.map { it.name }.toSet())
        assertEquals(40, t.size)
    }

    @Test fun corruptFileDoesNotBreakTheApp() = runBlocking {
        file.writeBytes(ByteArray(300) { (it * 37 + 11).toByte() })
        val a = open()
        assertEquals("falls back to defaults instead of throwing", Config(), SettingsStore.configFlow(a).first())
        SettingsStore.setToggle(a, "hideShorts", false)
        assertFalse(SettingsStore.configFlow(open()).first().hideShorts)
    }

    @Test fun truncatedFileDoesNotBreakTheApp() = runBlocking {
        val a = open()
        SettingsStore.setKeywords(a, "alpha")
        val whole = file.readBytes()
        file.writeBytes(whole.copyOf(whole.size / 2))
        val kw = SettingsStore.rawKeywordsFlow(open()).first()
        assertTrue(kw.isEmpty() || kw == listOf("alpha"))
    }
}
