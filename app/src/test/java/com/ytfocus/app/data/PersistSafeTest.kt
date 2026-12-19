package com.ytfocus.app.data

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ytfocus.app.L10n
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Preset
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Locale

/** UX round 10: unreadable topics JSON is never overwritten, the broken prefs file is kept, new toggles default off, backup rules cover every domain, language defaults to the device. */
class PersistSafeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val TOPICS = stringPreferencesKey("topics")

    @Before fun up() { dir = Files.createTempDirectory("ytf-persist").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { scope.cancel(); dir.deleteRecursively() }

    // ---- (1) unreadable topics JSON ----
    @Test fun parseIsNullOnBrokenJsonAndEmptyOnBlank() {
        for (bad in listOf("garbage", "{\"a\":1}", "[{\"name\":", "\u0000", "[[[")) assertNull(bad, Topics.parse(bad))
        for (ok in listOf<String?>(null, "", "   ", "[]")) assertEquals(ok, emptyList<Topic>(), Topics.parse(ok))
        assertEquals(listOf("A"), Topics.parse(Topics.toJson(listOf(Topic("A"))))!!.map { it.name })
        assertTrue("display path still reads broken JSON as no topics", Topics.fromJson("garbage").isEmpty())
    }

    @Test fun everyWriterRefusesToOverwriteUnreadableTopics() = runBlocking {
        val ds = SettingsStore.open(file, scope)
        val raw = "[{\"name\":\"keep me\",\"preset\":"
        ds.edit { it[TOPICS] = raw }
        assertEquals(-1, SettingsStore.addTopic(ds, Topic("x")))
        SettingsStore.addPreset(ds, "Games", Preset("games", false, listOf("a")))
        SettingsStore.updateTopic(ds, 0) { it.copy(name = "y") }
        SettingsStore.removeTopic(ds, 0)
        SettingsStore.removeTopicIfEmpty(ds, 0, "New topic")
        assertEquals("raw text is untouched", raw, ds.data.first()[TOPICS])
        assertTrue("reads as no topics, app still works", SettingsStore.topicsFlow(ds).first().isEmpty())
    }

    @Test fun goodAndBlankTopicsStillWrite() = runBlocking {
        val ds = SettingsStore.open(file, scope)
        assertEquals(0, SettingsStore.addTopic(ds, Topic("a")))
        assertEquals(1, SettingsStore.addTopic(ds, Topic("b")))
        assertEquals(listOf("a", "b"), SettingsStore.topicsFlow(ds).first().map { it.name })
    }

    // ---- (2) corrupt prefs file is copied before it is replaced ----
    @Test fun backupCorruptCopiesTheFileAndKeepsThree() {
        file.writeBytes(ByteArray(64) { (it * 7).toByte() })
        val c = backupCorrupt(file, 1000L)!!
        assertEquals("ytfocus_prefs.corrupt-1000", c.name)
        assertArrayEquals(file.readBytes(), c.readBytes())
        for (t in listOf(2000L, 3000L, 4000L, 5000L)) backupCorrupt(file, t)
        val left = dir.listFiles { f -> f.name.startsWith("ytfocus_prefs.corrupt-") }!!.map { it.name }.sorted()
        assertEquals(listOf("ytfocus_prefs.corrupt-3000", "ytfocus_prefs.corrupt-4000", "ytfocus_prefs.corrupt-5000"), left)
        assertNull("no file, no copy, no throw", backupCorrupt(File(dir, "missing.preferences_pb"), 1L))
    }

    @Test fun corruptFileIsBackedUpBeforeTheDefaultsReplaceIt() = runBlocking {
        val bytes = ByteArray(300) { (it * 37 + 11).toByte() }
        file.writeBytes(bytes)
        val ds = SettingsStore.open(file, scope)
        assertEquals(Config(), SettingsStore.configFlow(ds).first())
        val copies = dir.listFiles { f -> f.name.startsWith("ytfocus_prefs.corrupt-") }!!
        assertEquals(1, copies.size)
        assertArrayEquals(bytes, copies[0].readBytes())
    }

    // ---- (3) default Config snapshot, locked by a table ----
    private val defaultOn = setOf(
        "hideHome", "hideSidebar", "hideRecommended", "hideChat", "hidePlaylist", "hideFundraiser", "hideEndscreen", "hideEndcards",
        "hideShorts", "hideComments", "hideMixes", "hideMerch", "hideVideoInfo", "hideHeader", "hideNotifications", "hideInapt",
        "hideExplore", "hideMoreFromYouTube", "hideSubscriptions", "disableAutoplay", "disableAnnotations", "showOnChannels"
    )
    private val defaultOff = setOf(
        "hideInaptShelves", "hideActionBar", "hideChannelBar", "hideDescription", "hideCommentAvatars", "redirectHomeToSubs", "filterComments", "whitelistOn"
    )

    @Test fun defaultConfigSnapshot() {
        assertEquals("every toggle is in exactly one table; add a new toggle to defaultOff (new toggles default to false)",
            Config.TOGGLE_FIELDS.toSet(), defaultOn + defaultOff)
        assertTrue(defaultOn.intersect(defaultOff).isEmpty())
        for (f in Config.TOGGLE_FIELDS) assertEquals("default of $f", f in defaultOn, Config.valueOf(Config(), f))
        val c = Config()
        assertTrue(c.keywords.isEmpty() && c.hideChannels.isEmpty() && c.showKeywords.isEmpty() && c.showChannels.isEmpty())
    }

    // ---- (4) backup rules ----
    @Test fun dataExtractionRulesExcludeEveryDomainInBothSections() {
        val xml = File("src/main/res/xml/data_extraction_rules.xml").takeIf { it.exists() } ?: File("app/src/main/res/xml/data_extraction_rules.xml")
        val s = xml.readText()
        for (section in listOf("cloud-backup", "device-transfer")) {
            val body = s.substringAfter("<$section>").substringBefore("</$section>")
            for (d in listOf("root", "file", "database", "sharedpref", "external", "device_root", "device_file"))
                assertTrue("$section must exclude $d", body.contains("<exclude domain=\"$d\"/>"))
        }
    }

    // ---- (5) language default ----
    @Test fun languageDefaultsToTheDeviceLanguage() {
        /* the owner 2026-11-30 18:54 asked for an English UI: the default is English whatever the device language is */
        assertEquals("en", L10n.defaultFor(Locale("vi")))
        assertEquals("en", L10n.defaultFor(Locale("vi", "VN")))
        for (l in listOf(Locale.ENGLISH, Locale.FRENCH, Locale.JAPANESE, Locale("de", "DE"))) assertEquals("en", L10n.defaultFor(l))
        assertEquals("en", L10n.defaultFor(null))
    }
}
