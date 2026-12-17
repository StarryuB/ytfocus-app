package com.ytfocus.app.data

import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.KeywordText
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import org.json.JSONArray
import org.json.JSONObject

/** Everything a backup carries, in the shape the app uses it: every toggle in [Config.TOGGLE_FIELDS], the keyword box text, the topics, the language and the filter switch. */
internal data class BackupSettings(
    val toggles: Map<String, Boolean>,
    val keywords: String,
    val topics: List<Topic>,
    /** null = the file does not say (schema 1 and 2 had no language): the install keeps the one it has. */
    val language: String?,
    /** null = the file does not say: the stored switch is left as it is. */
    val wantOn: Boolean?
)

/** Why a backup file was refused. The UI turns each one into a line on the screen. */
internal enum class BackupProblem { NotJson, NotYtfocus, NoSchema, FutureSchema, Damaged, TooLarge, WriteFailed }

internal sealed class BackupRead {
    /** [schema] is the version the file itself declares; [notes] says what the migration had to fill in.
     *  [missingToggles] names the toggles the file did not carry (each takes its default); [topicsCutFrom] is the
     *  topic count the file had when the app's own cap dropped some, 0 when nothing was dropped. */
    data class Ok(val settings: BackupSettings, val schema: Int, val notes: List<String>,
                  val missingToggles: List<String> = emptyList(), val topicsCutFrom: Int = 0) : BackupRead()
    /** [detail] names the field that failed, for the log and for a test's message; never shown to the user. */
    data class Bad(val problem: BackupProblem, val detail: String = "") : BackupRead()
}

/**
 * The backup document: every setting the app keeps, in one JSON file the user can carry to another
 * install (or keep before a reinstall).
 *
 * The document is versioned on its own ("schema"), independent of the stored preferences format.
 * A file written by an older build is migrated up, one version at a time, before anything is applied;
 * a file from a NEWER build is refused whole instead of half-read, because its fields may mean
 * something this build does not know (dropping them silently would look like a successful restore
 * that lost settings).
 *
 * Shape, schema 3 (this build):
 * {
 *   "app": "ytfocus", "kind": "settings", "schema": 3,
 *   "exportedAt": "2026-12-15T02:10:00Z", "appVersion": "1.48",
 *   "settings": {
 *     "toggles": { "hideHome": true, ... },   // every Config.TOGGLE_FIELDS toggle
 *     "keywords": "line\nline",               // the keyword box text, as typed
 *     "topics": [ { "name": ..., "show": ..., "enabled": ..., "keywords": [...], "channels": [...], "preset": ..., "id": ... } ],
 *     "language": "en" | "vi",
 *     "wantOn": true                          // the filter switch the app brings back when it opens
 *   }
 * }
 *
 * The migration table is docs/settings-backup.md; SettingsBackupMigrationTest runs every version
 * through it and SettingsBackupCorruptTest covers every way a file can be damaged.
 */
internal object SettingsBackup {
    /** The version this build writes. A change of shape bumps it and adds a step to [migrate]. */
    const val SCHEMA = 3
    const val APP = "ytfocus"
    const val KIND = "settings"

    /** A file larger than this is refused before it is parsed: a runaway or hand-made file must not be able to fill the heap.
     *  The app's own limits (2000 keyword lines of 200 chars, 100 topics) keep a real backup around 1 MB, so this is ten times
     *  the largest settings a person can type, and no export this app writes is refused by its own import. */
    const val MAX_BYTES = 8 * 1024 * 1024

    /** A schema-3 file that carries less than half of this build's toggles is refused whole: this build's own export
     *  always writes all of them, so a file below half is hand-cut or damaged, and reading it would quietly reset
     *  most of the install to defaults. The comparison is against Config.TOGGLE_FIELDS.size, not a fixed number, so
     *  the rule keeps meaning "more than half lost" when a toggle is added. A schema-1 or schema-2 file is a real
     *  older file and is migrated above, so the rule is only for schema 3. */

    /** The document for [s]. Field order is the order a person reads it; topics keep the app's own topic JSON. */
    fun export(s: BackupSettings, exportedAt: String, appVersion: String): String {
        val toggles = JSONObject()
        for (f in Config.TOGGLE_FIELDS) toggles.put(f, s.toggles[f] ?: Config.valueOf(Config(), f))
        val settings = JSONObject()
            .put("toggles", toggles)
            .put("keywords", s.keywords)
            .put("topics", JSONArray(Topics.toJson(s.topics)))
            .put("language", s.language ?: "en")
            .put("wantOn", s.wantOn ?: true)
        return JSONObject()
            .put("app", APP).put("kind", KIND).put("schema", SCHEMA)
            .put("exportedAt", exportedAt).put("appVersion", appVersion)
            .put("settings", settings)
            .toString(2)
    }

    /**
     * [text] as settings. Never throws: every way a file can be wrong comes back as [BackupRead.Bad].
     * A byte-order mark, surrounding whitespace and a document written by an older build are all accepted.
     */
    fun read(text: String): BackupRead {
        val body = text.removePrefix("\uFEFF").trim()
        if (body.isEmpty()) return BackupRead.Bad(BackupProblem.Damaged, "empty")
        if (body.length > MAX_BYTES) return BackupRead.Bad(BackupProblem.TooLarge, "chars ${body.length}")
        val root = try { JSONObject(body) } catch (_: Throwable) { return BackupRead.Bad(BackupProblem.NotJson) }   /* Throwable: a very deep nesting is a StackOverflowError in the parser */
        /* A file from another app is named by its app/kind; a schema-1 or schema-2 file has neither, and its toggles name it instead. */
        val app = root.opt("app")
        if (app is String && app != APP) return BackupRead.Bad(BackupProblem.NotYtfocus, "app $app")
        val kind = root.opt("kind")
        if (kind is String && kind != KIND) return BackupRead.Bad(BackupProblem.NotYtfocus, "kind $kind")
        /* Some other JSON with a "schema" number in it must not read as "a backup with no settings" and reset the install:
           a file is ours only when it names the app, or carries our settings object, or (schema 1 and 2) our toggles object. */
        if (app != APP && root.optJSONObject("settings") == null && root.optJSONObject("toggles") == null)
            return BackupRead.Bad(BackupProblem.NotYtfocus, "no app, settings or toggles")
        val schema = when (val v = root.opt("schema")) {
            is Number -> v.toInt()
            else -> return BackupRead.Bad(BackupProblem.NoSchema, "schema ${root.opt("schema")}")
        }
        if (schema < 1) return BackupRead.Bad(BackupProblem.NoSchema, "schema $schema")
        if (schema > SCHEMA) return BackupRead.Bad(BackupProblem.FutureSchema, "schema $schema")
        var doc = root
        var v = schema
        while (v < SCHEMA) { doc = migrate(doc, v); v++ }
        val notes = ArrayList<String>(2)
        val read = readSettings(doc, notes) ?: return BackupRead.Bad(BackupProblem.Damaged, notes.lastOrNull() ?: "settings")
        val carried = Config.TOGGLE_FIELDS.size - read.missing.size
        if (schema == SCHEMA && carried * 2 < Config.TOGGLE_FIELDS.size)
            return BackupRead.Bad(BackupProblem.Damaged, "incomplete: only $carried of ${Config.TOGGLE_FIELDS.size} toggles")
        return BackupRead.Ok(read.settings, schema, notes, read.missing, read.topicsCutFrom)
    }

    /* ---------- migrations: one step per version, each one testable on its own ---------- */

    private fun migrate(d: JSONObject, from: Int): JSONObject = when (from) {
        1 -> v1to2(d)
        2 -> v2to3(d)
        else -> d   /* no step registered for this version: the shape is already the next one's */
    }

    /**
     * 1 -> 2: topics did not exist in schema 1. The key is added empty, so every later step and the
     * reader see the same fields. Nothing else moves.
     */
    internal fun v1to2(d: JSONObject): JSONObject = JSONObject(d.toString()).apply { if (!has("topics")) put("topics", JSONArray()) }

    /**
     * 2 -> 3: the fields move under "settings" and the document names its app and kind. Schema 2 had
     * no language and no filter switch: both stay absent, which the reader treats as "not said" (the
     * install keeps its own), so an old file never switches a user's language or starts the filter.
     */
    internal fun v2to3(d: JSONObject): JSONObject {
        val inner = JSONObject()
            .put("toggles", d.optJSONObject("toggles") ?: JSONObject())
            .put("keywords", (d.opt("keywords") as? String) ?: "")
            .put("topics", d.optJSONArray("topics") ?: JSONArray())
        return JSONObject().put("app", APP).put("kind", KIND).put("schema", 3).put("settings", inner)
    }

    /* ---------- the reader for the current shape ---------- */

    /** What reading the current shape gave: the settings, the toggles the file did not carry, and how many topics the cap dropped. */
    private class Read(val settings: BackupSettings, val missing: List<String>, val topicsCutFrom: Int)

    /** The settings of a schema-3 document, or null with the reason pushed onto [notes]. */
    private fun readSettings(doc: JSONObject, notes: MutableList<String>): Read? {
        val body = doc.optJSONObject("settings") ?: run { notes.add("no settings object"); return null }
        val tj = body.opt("toggles")
        if (tj != null && tj != JSONObject.NULL && tj !is JSONObject) { notes.add("toggles is not an object"); return null }
        val toggles = HashMap<String, Boolean>(Config.TOGGLE_FIELDS.size * 2)
        val missing = ArrayList<String>(0)
        for (f in Config.TOGGLE_FIELDS) {
            val raw = (tj as? JSONObject)?.opt(f)
            when {
                raw == null || raw == JSONObject.NULL -> { toggles[f] = Config.valueOf(Config(), f); missing.add(f) }
                raw is Boolean -> toggles[f] = raw
                else -> { notes.add("toggle $f is not true/false"); return null }
            }
        }
        if (missing.isNotEmpty()) notes.add("${missing.size} toggles not in the file take their default: ${missing.joinToString(", ")}")
        val keywords = when (val k = body.opt("keywords")) {
            null, JSONObject.NULL -> ""
            is String -> KeywordText.clamp(k)
            else -> { notes.add("keywords is not text"); return null }
        }
        val topics = when (val t = body.opt("topics")) {
            null, JSONObject.NULL -> emptyList()
            is JSONArray -> Topics.parse(t.toString()) ?: run { notes.add("topics cannot be read"); return null }
            is String -> Topics.parse(t) ?: run { notes.add("topics cannot be read"); return null }
            else -> { notes.add("topics is not a list"); return null }
        }
        val rawTopics = (body.opt("topics") as? JSONArray)?.length() ?: 0
        val cut = if (rawTopics > topics.size) rawTopics else 0
        if (cut > 0) notes.add("topics cut from $rawTopics to ${topics.size}")
        val language = when (val l = body.opt("language")) {
            null, JSONObject.NULL -> null
            is String -> if (l == "en" || l == "vi") l else { notes.add("language $l"); return null }
            else -> { notes.add("language is not text"); return null }
        }
        val wantOn = when (val w = body.opt("wantOn")) {
            null, JSONObject.NULL -> null
            is Boolean -> w
            else -> { notes.add("wantOn is not true/false"); return null }
        }
        return Read(BackupSettings(toggles, keywords, topics, language, wantOn), missing, cut)
    }
}
