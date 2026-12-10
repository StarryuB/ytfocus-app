package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.KeywordText
import com.ytfocus.app.inject.Topic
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
import java.util.Random

/**
 * lane/fuzz-cfg-r5. SettingsStore with a DataStore file whose values have the WRONG TYPE, unknown keys, huge values or damaged bytes. SYNTHETIC, NOT run (gradle paused).
 * RED by reading: Preferences.get(key) is an unchecked cast, so a toggle stored as a String (hand edit, restore from another build) throws
 * ClassCastException inside the configFlow map (every collector dies) and inside edit{} for topics; setToggle(unknown name) writes a junk key.
 */
class SettingsFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before fun up() { dir = Files.createTempDirectory("ytf-settings-fuzz").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scopes.forEach { it.cancel() }; dir.deleteRecursively() }

    private fun open(): DataStore<Preferences> {
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }

    @Test fun aToggleStoredWithAnotherTypeFallsBackToItsDefault() = runBlocking {
        val a = open()
        val d = Config()
        a.edit {
            it[stringPreferencesKey("hideShorts")] = "yes"
            it[intPreferencesKey("hideMixes")] = 7
            it[longPreferencesKey("hideHome")] = 1L
            it[doublePreferencesKey("hideChat")] = 1.5
            it[stringSetPreferencesKey("hideSidebar")] = setOf("a")
            it[booleanPreferencesKey("hideComments")] = false   /* a good one next to the bad ones must still be read */
        }
        val c = SettingsStore.configFlow(a).first()
        assertEquals(d.hideShorts, c.hideShorts); assertEquals(d.hideMixes, c.hideMixes); assertEquals(d.hideHome, c.hideHome)
        assertEquals(d.hideChat, c.hideChat); assertEquals(d.hideSidebar, c.hideSidebar)
        assertFalse(c.hideComments)
    }
    @Test fun everyToggleWithEveryWrongTypeNeverThrows() = runBlocking {
        val a = open()
        for (f in Config.TOGGLE_FIELDS) a.edit { it[stringPreferencesKey(f)] = "true" }
        assertEquals(Config(), SettingsStore.configFlow(a).first())
        for (f in Config.TOGGLE_FIELDS) a.edit { it[intPreferencesKey(f)] = 1 }
        assertEquals(Config(), SettingsStore.configFlow(a).first())
        SettingsStore.setToggle(a, "hideShorts", false)   /* writing over a wrong-typed value repairs it */
        assertFalse(SettingsStore.configFlow(a).first().hideShorts)
    }
    @Test fun keywordsStoredAsABooleanOrIntAreEmpty() = runBlocking {
        val a = open()
        a.edit { it[booleanPreferencesKey("keywords")] = true }
        assertTrue(SettingsStore.rawKeywordsFlow(a).first().isEmpty())
        assertEquals(emptyList<String>(), SettingsStore.configFlow(a).first().keywords)
        a.edit { it[intPreferencesKey("keywords")] = 5 }
        assertTrue(SettingsStore.rawKeywordsFlow(a).first().isEmpty())
        SettingsStore.setKeywords(a, "alpha")
        assertEquals(listOf("alpha"), SettingsStore.rawKeywordsFlow(a).first())
    }
    @Test fun topicsStoredAsAnotherTypeAreEmptyAndEditsStillWork() = runBlocking {
        val a = open()
        a.edit { it[booleanPreferencesKey("topics")] = true }
        assertTrue(SettingsStore.topicsFlow(a).first().isEmpty())
        SettingsStore.configFlow(a).first()
        assertEquals(0, SettingsStore.addTopic(a, Topic("t", false, true, listOf("k"))))
        assertEquals(listOf("t"), SettingsStore.topicsFlow(a).first().map { it.name })
        a.edit { it[intPreferencesKey("topics")] = 3 }
        SettingsStore.updateTopic(a, 0) { it }; SettingsStore.removeTopic(a, 0); SettingsStore.removeTopicIfEmpty(a, 0, "New")
        SettingsStore.addPreset(a, "p", com.ytfocus.app.inject.Preset("id", false, listOf("k")))
    }
    @Test fun anUnknownToggleNameIsNotStored() = runBlocking {
        val a = open()
        for (n in listOf("nonsense", "", "keywords", "topics", "hideShorts ", "../x", "a".repeat(5000))) SettingsStore.setToggle(a, n, true)
        val keys = a.data.first().asMap().keys.map { it.name }
        assertTrue("stored: $keys", keys.isEmpty())
        assertEquals(Config(), SettingsStore.configFlow(a).first())
    }
    @Test fun aKnownToggleStillStores_regression() = runBlocking {
        val a = open()
        SettingsStore.setToggle(a, "hideShorts", false)
        assertFalse(SettingsStore.configFlow(open()).first().hideShorts)
    }
    @Test fun aFourMegabyteKeywordsValueWrittenBehindOurBackIsBounded_regression() = runBlocking {
        val a = open()
        val big = (1..400_000).joinToString("\n") { "word$it" }   /* about 4 MB, 400k lines */
        a.edit { it[stringPreferencesKey("keywords")] = big }
        val t0 = System.nanoTime()
        val c = SettingsStore.configFlow(a).first()
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("${c.keywords.size} keywords", c.keywords.size <= KeywordText.MAX_LINES)
        assertTrue("took $ms ms (a hang detector, not a speed claim)", ms < com.ytfocus.app.Slow.ms(60_000))
    }
    @Test fun tenThousandStoredTopicsAreBounded_regression() = runBlocking {
        val a = open()
        val json = "[" + (1..10_000).joinToString(",") { """{"name":"t$it","keywords":["k$it"]}""" } + "]"
        a.edit { it[stringPreferencesKey("topics")] = json }
        assertTrue(SettingsStore.topicsFlow(a).first().size <= Topics.MAX_TOPICS)
        assertTrue(SettingsStore.configFlow(a).first().keywords.size <= Topics.MAX_COMPILED)
    }
    @Test fun topicsJsonOfEveryShapeGivesDefaultsNotAThrow_regression() = runBlocking {
        val a = open()
        for (j in listOf("", " ", "null", "[]", "{}", "[[]]", "[null]", "[1,2]", "{\"a\":[}", "\u0000", "[{\"name\":[],\"keywords\":{}}]", "[{\"keywords\":\"x\"}]", "[{\"show\":\"maybe\",\"enabled\":7}]", "[".repeat(3000))) {
            a.edit { it[stringPreferencesKey("topics")] = j }
            SettingsStore.topicsFlow(a).first(); SettingsStore.configFlow(a).first()
        }
    }
    @Test fun duplicateTopicIdsAndNamesStayAsStored_pin() {
        val l = Topics.fromJson("""[{"name":"a","preset":"p"},{"name":"a","preset":"p"}]""")
        assertEquals(2, l.size)
        /* addPreset refuses a second copy of the same preset id or name */
        val json = Topics.addPreset(Topics.toJson(l), "a", com.ytfocus.app.inject.Preset("p", false, listOf("k")))
        assertEquals(2, Topics.fromJson(json).size)
    }

    @Test fun damagedFilesNeverBreakTheFlows_regression() = runBlocking {
        val a = open()
        SettingsStore.setKeywords(a, "alpha\nbeta"); SettingsStore.setToggle(a, "hideShorts", false)
        SettingsStore.addTopic(a, Topic("t", true, true, listOf("k"), listOf("c")))
        val good = file.readBytes()
        val r = Random(3)
        repeat(40) { n ->
            val m = good.copyOf()
            when (n % 4) {
                0 -> for (k in 0 until 1 + r.nextInt(4)) m[r.nextInt(m.size)] = r.nextInt(256).toByte()
                1 -> { /* truncated */ }
                2 -> for (k in 0 until 3) m[r.nextInt(m.size)] = 0xFF.toByte()
                else -> {}
            }
            file.writeBytes(if (n % 4 == 1) m.copyOf(r.nextInt(m.size)) else if (n % 4 == 3) m + ByteArray(r.nextInt(50)) { r.nextInt(256).toByte() } else m)
            val b = open()
            SettingsStore.configFlow(b).first(); SettingsStore.rawKeywordsFlow(b).first(); SettingsStore.topicsFlow(b).first()
            SettingsStore.setToggle(b, "hideHome", n % 2 == 0)
            assertEquals(n % 2 == 0, SettingsStore.configFlow(b).first().hideHome)
        }
    }
}
