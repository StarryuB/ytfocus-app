package com.ytfocus.app.data

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topics
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * One test per backup schema version: a file written by an older build is migrated up and read as the
 * settings it meant; a file from a newer build is refused whole. The table these tests walk is
 * docs/settings-backup.md ("Migration table"), which must list every step named here.
 *
 * Schema history (each one is a real shape an installed build wrote):
 *   1  {schema, toggles, keywords}                                (before topics existed)
 *   2  {schema, toggles, keywords, topics}                        (topics added; no ids, no enabled)
 *   3  {app, kind, schema, exportedAt, appVersion, settings{...}}  (this build)
 */
class SettingsBackupMigrationTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun toggles(vararg pairs: Pair<String, Boolean>): JSONObject = JSONObject().apply { for ((k, v) in pairs) put(k, v) }

    private fun v1(t: JSONObject = toggles("hideShorts" to false), keywords: String = "skibidi\n=game"): String =
        JSONObject().put("schema", 1).put("toggles", t).put("keywords", keywords).toString()

    private val v2Topics = """[{"name":"Games","show":false,"keywords":["minecraft","=roblox"],"channels":["TED"]},{"name":"Study","show":true,"enabled":false,"keywords":["lecture"],"channels":[]}]"""

    private fun v2(t: JSONObject = toggles("hideHome" to false), keywords: String = "alpha", topics: String = v2Topics): String =
        JSONObject().put("schema", 2).put("toggles", t).put("keywords", keywords).put("topics", JSONArray(topics)).toString()

    private fun v3(settings: JSONObject): String =
        JSONObject().put("app", "ytfocus").put("kind", "settings").put("schema", 3)
            .put("exportedAt", "2026-12-15T02:10:00Z").put("appVersion", "1.48").put("settings", settings).toString()

    /** Every toggle this build has, at its default: what a real schema-3 export carries. */
    private fun fullToggles(): JSONObject = JSONObject().apply {
        for (f in Config.TOGGLE_FIELDS) put(f, Config.valueOf(Config(), f))
    }

    private fun v3Full(extra: JSONObject = JSONObject()): String {
        val inner = JSONObject().put("toggles", fullToggles()).put("keywords", "").put("topics", JSONArray())
        for (k in extra.keys()) inner.put(k, extra.get(k))
        return v3(inner)
    }

    private fun ok(text: String): BackupRead.Ok {
        val r = SettingsBackup.read(text)
        return r as? BackupRead.Ok ?: throw AssertionError("expected a readable backup, got $r")
    }

    private fun bad(text: String): BackupRead.Bad {
        val r = SettingsBackup.read(text)
        return r as? BackupRead.Bad ?: throw AssertionError("expected a refusal, got $r")
    }

    /* ---------- schema 1 ---------- */

    @Test fun schema1FileGivesTogglesKeywordsAndNothingElse() {
        val r = ok(v1())
        assertEquals(1, r.schema)
        assertFalse(r.settings.toggles["hideShorts"]!!)
        assertEquals("every toggle the file does not have takes its default", Config.valueOf(Config(), "hideHome"), r.settings.toggles["hideHome"])
        assertEquals(30, r.settings.toggles.size)
        assertEquals("skibidi\n=game", r.settings.keywords)
        assertTrue("schema 1 had no topics", r.settings.topics.isEmpty())
        assertNull("schema 1 did not say the language: the install keeps its own", r.settings.language)
        assertNull("schema 1 did not say the switch: the stored one is left alone", r.settings.wantOn)
        assertTrue("the missing toggles are reported", r.notes.any { it.contains("toggles not in the file") })
    }

    @Test fun v1to2AddsAnEmptyTopicListAndKeepsEverythingElse() {
        val out = SettingsBackup.v1to2(JSONObject(v1()))
        assertTrue(out.has("topics"))
        assertEquals(0, out.getJSONArray("topics").length())
        assertEquals("skibidi\n=game", out.getString("keywords"))
        assertFalse(out.getJSONObject("toggles").getBoolean("hideShorts"))
    }

    /* ---------- schema 2 ---------- */

    @Test fun schema2TopicsAreReadWithTheirDefaultsAndIds() {
        val r = ok(v2())
        assertEquals(2, r.schema)
        assertEquals(listOf("Games", "Study"), r.settings.topics.map { it.name })
        assertEquals(listOf(false, true), r.settings.topics.map { it.show })
        assertEquals("a topic without enabled is on", listOf(true, false), r.settings.topics.map { it.enabled })
        assertEquals(listOf("minecraft", "=roblox"), r.settings.topics[0].keywords)
        assertEquals(listOf("TED"), r.settings.topics[0].channels)
        assertTrue("a topic without an id gets a stable one", r.settings.topics.all { it.id.isNotBlank() })
        assertNull(r.settings.language)
        assertNull(r.settings.wantOn)
    }

    @Test fun v2to3WrapsTheFieldsAndNamesTheDocument() {
        val out = SettingsBackup.v2to3(JSONObject(v2()))
        assertEquals("ytfocus", out.getString("app"))
        assertEquals("settings", out.getString("kind"))
        assertEquals(3, out.getInt("schema"))
        val inner = out.getJSONObject("settings")
        assertEquals("alpha", inner.getString("keywords"))
        assertFalse(inner.getJSONObject("toggles").getBoolean("hideHome"))
        assertEquals(2, inner.getJSONArray("topics").length())
        assertFalse("a schema-2 file must not invent a language", inner.has("language"))
        assertFalse("a schema-2 file must not invent a switch", inner.has("wantOn"))
    }

    @Test fun aSchema2FileWithoutTopicsReadsAsNoTopics() {
        val r = ok(JSONObject().put("schema", 2).put("toggles", toggles()).put("keywords", "k").toString())
        assertTrue(r.settings.topics.isEmpty())
    }

    /* ---------- schema 3 ---------- */

    @Test fun schema3RoundTripKeepsEverything() {
        val original = BackupSettings(
            toggles = Config.TOGGLE_FIELDS.associateWith { Config.valueOf(Config(), it) }.toMutableMap().apply {
                put("hideShorts", false); put("hideInaptShelves", true); put("redirectHomeToSubs", true)
            },
            keywords = "skibidi\n=roblox\n^review",
            topics = Topics.parse("""[{"name":"Games","show":false,"enabled":true,"keywords":["minecraft"],"channels":["TED"],"preset":"games","id":"t1"}]""")!!,
            language = "vi",
            wantOn = false
        )
        val r = ok(SettingsBackup.export(original, "2026-12-15T02:10:00Z", "1.48"))
        assertEquals(3, r.schema)
        assertEquals(original.toggles, r.settings.toggles)
        assertEquals(original.keywords, r.settings.keywords)
        assertEquals(original.topics, r.settings.topics)
        assertEquals("vi", r.settings.language)
        assertEquals(false, r.settings.wantOn)
        assertTrue("nothing to fill in", r.notes.isEmpty())
    }

    @Test fun theExportedDocumentNamesItselfAndItsVersion() {
        val doc = JSONObject(SettingsBackup.export(BackupSettings(emptyMap(), "", emptyList(), "en", true), "2026-12-15T02:10:00Z", "1.48"))
        assertEquals("ytfocus", doc.getString("app"))
        assertEquals("settings", doc.getString("kind"))
        assertEquals(SettingsBackup.SCHEMA, doc.getInt("schema"))
        assertEquals("2026-12-15T02:10:00Z", doc.getString("exportedAt"))
        assertEquals("1.48", doc.getString("appVersion"))
        assertEquals("every toggle is written, at its default when the map has none",
            30, doc.getJSONObject("settings").getJSONObject("toggles").length())
    }

    /* ---------- refusals ---------- */

    @Test fun aFileFromANewerBuildIsRefusedWhole() {
        val r = bad(v3(JSONObject()).replace("\"schema\":3", "\"schema\":4"))
        assertEquals(BackupProblem.FutureSchema, r.problem)
    }

    @Test fun aFileWithNoSchemaIsRefused() {
        assertEquals(BackupProblem.NoSchema, bad("""{"toggles":{},"keywords":""}""").problem)
        assertEquals(BackupProblem.NoSchema, bad("""{"schema":"3","settings":{}}""").problem)
        assertEquals(BackupProblem.NoSchema, bad("""{"schema":0,"settings":{}}""").problem)
    }

    @Test fun anotherAppsDocumentIsRefused() {
        assertEquals(BackupProblem.NotYtfocus, bad("""{"app":"other","kind":"settings","schema":3,"settings":{}}""").problem)
        assertEquals(BackupProblem.NotYtfocus, bad("""{"app":"ytfocus","kind":"bookmarks","schema":3,"settings":{}}""").problem)
        assertEquals("JSON with a schema number but none of our fields must not read as an empty backup",
            BackupProblem.NotYtfocus, bad("""{"schema":1,"hello":"world"}""").problem)
    }

    @Test fun brokenJsonIsRefused() {
        assertEquals(BackupProblem.NotJson, bad(v1().substring(0, 12)).problem)
        assertEquals(BackupProblem.NotJson, bad("[1,2,3]").problem)
        assertEquals(BackupProblem.Damaged, bad("   ").problem)
    }

    @Test fun aToggleThatIsNotTrueOrFalseIsRefused() {
        val r = bad(v3(JSONObject().put("toggles", JSONObject().put("hideHome", "yes")).put("keywords", "").put("topics", JSONArray())))
        assertEquals(BackupProblem.Damaged, r.problem)
        assertTrue(r.detail.contains("hideHome"))
    }

    @Test fun topicsThatCannotBeReadAreRefused() {
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()).put("topics", "oops"))).problem)
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()).put("topics", "[{\"name\":"))).problem)
    }

    @Test fun anUnknownLanguageIsRefused() {
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()).put("language", "fr"))).problem)
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()).put("language", 1))).problem)
    }

    @Test fun aSwitchThatIsNotTrueOrFalseIsRefused() {
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()).put("wantOn", "on"))).problem)
    }

    @Test fun aFileOverTheSizeCapIsRefusedBeforeItIsParsed() {
        assertEquals(BackupProblem.TooLarge, bad("x".repeat(SettingsBackup.MAX_BYTES + 1)).problem)
    }

    /* ---------- what a damaged-but-readable file is allowed to do ---------- */

    @Test fun aByteOrderMarkAndSurroundingSpaceAreAccepted() {
        val r = ok("\uFEFF\n  " + v1() + "\n\n")
        assertEquals(1, r.schema)
    }

    @Test fun toggleKeysThisBuildDoesNotKnowAreIgnored() {
        val t = toggles("hideShorts" to false).put("fromAFutureBuild", true)
        val r = ok(v1(t))
        assertEquals(30, r.settings.toggles.size)
        assertFalse(r.settings.toggles.containsKey("fromAFutureBuild"))
    }

    @Test fun keywordsOverTheBoxLimitAreCutToWhatTheAppStores() {
        val many = (1..2500).joinToString("\n") { "kw$it" }
        val r = ok(v1(keywords = many))
        assertEquals(com.ytfocus.app.inject.KeywordText.MAX_LINES, com.ytfocus.app.inject.KeywordText.lines(r.settings.keywords).size)
    }

    @Test fun topicsOverTheCapAreCutAndTheCutIsReported() {
        val arr = JSONArray()
        for (i in 1..150) arr.put(JSONObject().put("name", "t$i").put("keywords", JSONArray().put("k$i")))
        val r = ok(v3(JSONObject().put("toggles", fullToggles()).put("topics", arr)))
        assertEquals(Topics.MAX_TOPICS, r.settings.topics.size)
        assertTrue(r.notes.any { it.contains("topics cut from 150") })
        assertEquals("the count the file had is reported, so the screen can warn", 150, r.topicsCutFrom)
    }

    /* ---------- a schema-3 file that lost toggles: refuse it whole, or say how many went back to defaults ---------- */

    @Test fun aSchema3FileWithEveryToggleReadsAllOfThem() {
        val r = ok(v3Full())
        assertEquals(Config.TOGGLE_FIELDS.size, r.settings.toggles.size)
        assertTrue("a complete file names no missing toggle: ${r.missingToggles}", r.missingToggles.isEmpty())
        assertEquals("nothing was cut", 0, r.topicsCutFrom)
    }

    @Test fun aSchema3FileMissingThreeTogglesImportsAndNamesThem() {
        val drop = Config.TOGGLE_FIELDS.take(3)
        val t = fullToggles().apply { for (f in drop) remove(f) }
        val r = ok(v3(JSONObject().put("toggles", t).put("keywords", "").put("topics", JSONArray())))
        assertEquals("the three the file lost are named for the screen", drop.sorted(), r.missingToggles.sorted())
        assertEquals("every toggle is still in the result, the missing ones at their default", Config.TOGGLE_FIELDS.size, r.settings.toggles.size)
        assertEquals(Config.valueOf(Config(), drop.first()), r.settings.toggles[drop.first()])
    }

    @Test fun aSchema3FileMissingMoreThanHalfIsRefusedWhole() {
        val drop = Config.TOGGLE_FIELDS.drop(9)   /* 20 missing, 9 carried */
        val t = fullToggles().apply { for (f in drop) remove(f) }
        val r = bad(v3(JSONObject().put("toggles", t).put("keywords", "").put("topics", JSONArray())))
        assertEquals(BackupProblem.Damaged, r.problem)
        assertTrue("the detail names the count: ${r.detail}", r.detail.contains("incomplete: only 9 of ${Config.TOGGLE_FIELDS.size} toggles"))
    }

    @Test fun anEmptySettingsObjectIsRefusedInsteadOfResettingEverything() {
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject())).problem)
        assertEquals(BackupProblem.Damaged, bad(v3(JSONObject().put("toggles", JSONObject()))).problem)
    }

    @Test fun aSchema2FileWithFewTogglesStillImports() {
        /* schema 1 and 2 are real files from older builds, written before the rule: they are migrated, not refused */
        val r = ok(v2(toggles("hideHome" to false)))
        assertEquals(2, r.schema)
        assertEquals(Config.TOGGLE_FIELDS.size, r.settings.toggles.size)
        assertEquals("a schema-2 file is not held to the schema-3 count rule", Config.TOGGLE_FIELDS.size - 1, r.missingToggles.size)
    }

    @Test fun aFileFromTheOneOhBuildLosesOnlyTheToggleThatArrivedAfterIt() {
        /* The published 1.0 wrote schema 3 with the 29 toggles it had; whitelistOn came later. Such a file is a real
           upgrade path, so it must import, and the line the user sees must name exactly one setting back at its default. */
        val t = fullToggles().apply { remove("whitelistOn") }
        val r = ok(v3(JSONObject().put("toggles", t).put("keywords", "old keyword").put("topics", JSONArray())))
        assertEquals("only the toggle that did not exist when the file was written", listOf("whitelistOn"), r.missingToggles)
        assertEquals(false, r.settings.toggles["whitelistOn"])
        assertTrue("the note names it: ${r.notes}", r.notes.any { it.contains("whitelistOn") })
        assertEquals("the rest of the file still comes through", "old keyword", r.settings.keywords)
    }
}
