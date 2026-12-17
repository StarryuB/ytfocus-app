package com.ytfocus.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.ytfocus.app.L10n
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import okio.buffer
import okio.source

/** A file that cannot be parsed (torn write, disk full, bad restore) starts over from defaults, and the original bytes stay next to it as "ytfocus_prefs.corrupt-<ms>" (newest 3 kept). Without a handler the flow throws CorruptionException into every collector. */
internal fun corruptionHandler(file: File): androidx.datastore.core.handlers.ReplaceFileCorruptionHandler<Preferences> =
    androidx.datastore.core.handlers.ReplaceFileCorruptionHandler { keepCorruptCopy(file); restoreGood(file) ?: emptyPreferences() }

/** "ytfocus_prefs.bak" next to the settings file: the last file that read and was not empty, copied at open. A damaged file is replaced by it (edits since the last start are not in it). */
private fun goodCopyFile(file: File) = File(file.parentFile, file.name.substringBefore('.') + ".bak")

/** The file as Preferences, or null when it is missing, empty, cannot be read or the read runs past the 2 s budget. Never throws. [read] is the blocking read (a seam for tests). */
internal fun readPrefsFile(f: File, budgetMs: Long = 2_000L, read: (File) -> Preferences? = { readPrefsBlocking(it, budgetMs) }): Preferences? = try {
    if (!f.isFile || f.length() == 0L) null
    else {
        /* the read is blocking (no suspension point), so a coroutine timeout cannot cut it: it runs on a daemon thread and the caller stops waiting at the budget.
           A read that never returns keeps that one thread; a timeout reads as null, same as a damaged file. */
        val box = arrayOfNulls<Preferences>(1); val done = java.util.concurrent.CountDownLatch(1)
        Thread { try { box[0] = read(f) } catch (_: Throwable) { } finally { done.countDown() } }.also { it.isDaemon = true; it.name = "ytf-prefs-read"; it.start() }
        if (done.await(budgetMs, java.util.concurrent.TimeUnit.MILLISECONDS)) box[0] else null
    }
} catch (_: Throwable) { null }

/** The blocking read behind the readPrefsFile seam. The latch there is the real bound: blocking IO has no suspension point a coroutine timeout can cut.
    withTimeoutOrNull covers any suspension inside readFrom and keeps the start-latency rule that every runBlocking carries a timeout. */
private fun readPrefsBlocking(f: File, budgetMs: Long): Preferences? = kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(budgetMs) { f.source().buffer().use { androidx.datastore.preferences.core.PreferencesSerializer.readFrom(it) } } }

/** Copies [file] to the good copy (temp file, then rename) when it reads and is not empty. A damaged or empty file never replaces the copy. Never throws. */
internal fun keepGoodCopy(file: File) {
    val bak = goodCopyFile(file); val tmp = File(bak.parentFile, bak.name + ".tmp")
    try {
        if (readPrefsFile(file) == null) return
        file.copyTo(tmp, overwrite = true)
        if (!tmp.renameTo(bak)) { bak.delete(); tmp.renameTo(bak) }
    } catch (_: Throwable) { try { tmp.delete() } catch (_: Throwable) {} }
}

/** What the good copy holds, or null when there is none, it cannot be read or it is empty. */
internal fun restoreGood(file: File): Preferences? = readPrefsFile(goodCopyFile(file))?.takeIf { it.asMap().isNotEmpty() }

/** Copies the damaged file aside before it is replaced ("ytfocus_prefs.corrupt-<ms>", newest 3 kept: backupCorrupt). Never throws; an empty file has nothing to keep. */
internal fun keepCorruptCopy(file: File) { if (file.isFile && file.length() > 0L) backupCorrupt(file) }

/** Copies [file] next to itself as "<base>.corrupt-<now>" and keeps the newest 3 copies. Never throws: a failed copy must not stop the reset. Returns the copy or null. */
internal fun backupCorrupt(file: File, now: Long = System.currentTimeMillis(), copy: (File, File) -> Unit = { from, to -> from.copyTo(to, overwrite = true) }): File? = try {
    if (!file.isFile) null else {
        val base = file.name.substringBefore('.')
        val dest = File(file.parentFile, "$base.corrupt-$now")
        try { copy(file, dest) } catch (e: Throwable) { dest.delete(); throw e }   /* a full disk leaves a truncated copy: it must not stay and count as one of the newest 3 */
        file.parentFile?.listFiles { f -> f.name.startsWith("$base.corrupt-") }
            ?.sortedByDescending { it.name.removePrefix("$base.corrupt-").toLongOrNull() ?: 0L }?.drop(3)?.forEach { it.delete() }
        dest
    }
} catch (_: Throwable) { null }

@Volatile private var appStore: DataStore<Preferences>? = null
/** Tests only: forget the cached DataStore so the next use opens the file under the current test's filesDir (a Robolectric test gets a fresh one). */
@Volatile private var appScope: kotlinx.coroutines.CoroutineScope? = null
internal fun resetStoreForTest() {
    /* cancel the old store's scope too: DataStore keeps the file "active" until its scope ends, so a write that a finished test left behind and that
       reaches the getter below after this reset opened a SECOND store on the same file ("multiple DataStores active for the same file") */
    releaseStoreScope(appScope); appScope = null; appStore = null
}

/** Ends a DataStore scope and waits (at most [timeoutMs]) until the store let go of its file: a new store on the same file may be opened right after. */
internal fun releaseStoreScope(scope: kotlinx.coroutines.CoroutineScope?, timeoutMs: Long = 2000L) {
    val job = scope?.coroutineContext?.get(kotlinx.coroutines.Job) ?: return
    /* cancel() alone returns at once; DataStore frees the file only when the scope's job has completed */
    kotlinx.coroutines.runBlocking { kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { job.cancelAndJoin() } }
}

/** Same file as the old preferencesDataStore("ytfocus_prefs") delegate (filesDir/datastore/ytfocus_prefs.preferences_pb), built by hand so the corruption handler knows the path. */
private val Context.dataStore: DataStore<Preferences>
    get() = appStore ?: synchronized(SettingsStore) {
        appStore ?: kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()).let { sc ->
            SettingsStore.open(applicationContext.preferencesDataStoreFile("ytfocus_prefs"), sc).also { appScope = sc; appStore = it }
        }
    }

/**
 * Everything the app persists for filtering, on a plain DataStore so JVM tests can open the same file twice
 * (a second open is a process restart). Key names are a stored format: never rename one, add new ones with a default.
 */
internal object SettingsStore {
    /** A write that fails (read-only or missing directory, full disk) must not escape: Settings.* runs inside scope.launch in the screens, where an exception ends the app. The old file stays as it is. */
    private suspend fun guarded(what: String, block: suspend () -> Unit) {
        try { block() } catch (e: java.io.IOException) { com.ytfocus.app.proxy.SwallowLog.w("prefs write $what", e) }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("prefs write $what", e) }   /* a throwing transform must not end the app from a UI coroutine */
    }
    /** A store that cannot be read (permissions, I/O error, or any other exception the platform throws: IllegalStateException, SecurityException...) reads as defaults for this run; the file itself is not touched. Cancellation is never swallowed. */
    private fun Flow<Preferences>.safe(): Flow<Preferences> = catch { e ->
        if (e is kotlinx.coroutines.CancellationException) throw e
        com.ytfocus.app.proxy.SwallowLog.w("prefs read", e); emit(emptyPreferences())
    }

    /** [guarded] with an answer: true when the write landed, false when the failure was swallowed into the log. A screen that shows the saved
        text must read this, so a write that did not land is said in one line instead of looking saved. Callers that do not need the answer keep
        using [guarded], whose behaviour is unchanged. */
    private suspend fun guardedOr(what: String, block: suspend () -> Unit): Boolean {
        try { block(); return true } catch (e: java.io.IOException) { com.ytfocus.app.proxy.SwallowLog.w("prefs write $what", e); return false }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("prefs write $what", e); return false }   /* a throwing transform must not end the app from a UI coroutine */
    }

    /**
     * What YtVpnService runs for the life of the service: every Config of [flow] goes to [apply] (FilterConfig.update). Nothing that leaves the flow may kill the
     * process (an uncaught exception on a Default thread) or end the collection (settings frozen until a restart): a failure is logged and the flow is collected again
     * after a pause (250 ms, doubling to 30 s; back to 250 ms once a value arrived). Only cancellation ends it. Pass a STRICT flow ([configFlowStrict]): a failure then
     * applies nothing, so the last good Config stays (a read error must never quietly loosen the filter to defaults).
     */
    internal fun followConfig(scope: kotlinx.coroutines.CoroutineScope, flow: Flow<Config>, apply: (Config) -> Unit = { com.ytfocus.app.inject.FilterConfig.update(it) }): kotlinx.coroutines.Job =
        scope.launch {
            var pause = 250L
            while (isActive) {
                try { flow.collect { pause = 250L; apply(it) } }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("config follow", e) }
                delay(pause); pause = minOf(30_000L, pause * 2)
            }
        }

    val KEYWORDS = stringPreferencesKey("keywords")
    /** Channel whitelist: one channel name per line, same box limits as the keyword box. */
    val WHITELIST = stringPreferencesKey("whitelist")
    val TOPICS = stringPreferencesKey("topics")

    /** The stored format's own version, written by every restore and reset. A file from before this key existed reads as [STORED_SCHEMA].
        The key names are the format (see the class comment), so a change of shape adds a key with a default; this number is here so a
        change that cannot be expressed that way (a value whose meaning changes) has a version to migrate from. */
    val SCHEMA_KEY = intPreferencesKey("prefs_schema")
    const val STORED_SCHEMA = 1

    /** The user's last choice for the filter switch, so opening the app can bring it back (see AutoStart). */
    val WANT_ON = booleanPreferencesKey("want_on")

    /** Typed reads that never throw: Preferences.get is an unchecked cast, so a value of another type (hand edit, restore from another build) would throw ClassCastException at the use site. */
    private fun Preferences.bool(name: String): Boolean? = asMap()[booleanPreferencesKey(name)] as? Boolean
    private fun Preferences.str(key: Preferences.Key<String>): String? = asMap()[key] as? String

    fun open(file: File, scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO + kotlinx.coroutines.SupervisorJob()),
             keep: (File) -> Unit = ::keepGoodCopy, keepBudgetMs: Long = 2_000L): DataStore<Preferences> {
        /* the good-copy step is blocking file I/O and open() runs on the main thread (YtVpnService.onCreate, before startForeground) under a lock:
           it runs on a daemon thread and open() waits at most keepBudgetMs. A step that outlives the budget finishes later; it only copies a file that reads, so a late copy is still a good copy. */
        val done = java.util.concurrent.CountDownLatch(1)
        Thread { try { keep(file) } catch (_: Throwable) { } finally { done.countDown() } }.also { it.isDaemon = true; it.name = "ytf-prefs-keep"; it.start() }
        done.await(keepBudgetMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        return PreferenceDataStoreFactory.create(corruptionHandler = corruptionHandler(file), scope = scope, produceFile = { file })
    }

    /** Reads as defaults when the store fails (first load, screens). The long-lived follower uses [configFlowStrict] instead: a failure there must keep the last Config, not loosen the filter. */
    fun configFlow(ds: DataStore<Preferences>): Flow<Config> = ds.data.safe().toConfig()

    /** Same Configs, but a store failure ends the flow with its exception (nothing is emitted for it): [followConfig] logs it and collects again, FilterConfig keeps the last good value. */
    fun configFlowStrict(ds: DataStore<Preferences>): Flow<Config> = ds.data.toConfig()

    private fun Flow<Preferences>.toConfig(): Flow<Config> =
        map { p ->
            var c = Config()
            for (f in Config.TOGGLE_FIELDS) {
                c = Config.with(c, f, p.bool(f) ?: Config.valueOf(Config(), f))
            }
            val kw = com.ytfocus.app.inject.KeywordText.lines(p.str(KEYWORDS).orEmpty())
            val wl = com.ytfocus.app.inject.KeywordText.lines(p.str(WHITELIST).orEmpty())
            Topics.compile(c.copy(keywords = kw, whitelist = wl), Topics.fromJson(p.str(TOPICS)))
        }

    fun rawWhitelistFlow(ds: DataStore<Preferences>): Flow<List<String>> =
        ds.data.safe().map { p -> com.ytfocus.app.inject.KeywordText.lines(p.str(WHITELIST).orEmpty()) }

    fun rawKeywordsFlow(ds: DataStore<Preferences>): Flow<List<String>> =
        ds.data.safe().map { p -> com.ytfocus.app.inject.KeywordText.lines(p.str(KEYWORDS).orEmpty()) }

    fun topicsFlow(ds: DataStore<Preferences>): Flow<List<Topic>> =
        ds.data.safe().map { Topics.fromJson(it.str(TOPICS)) }

    /** Topics JSON that cannot be read is never overwritten (the user keeps the raw text; a repair or the next good restore can still read it). */
    private fun unreadable(cur: String?): Boolean = Topics.parse(cur) == null

    /** Index of the new topic, or -1 when stored topics are unreadable and nothing was written. */
    suspend fun addTopic(ds: DataStore<Preferences>, t: Topic): Int {
        var n = -1
        guarded("edit") {
            var at = -1
            ds.edit { val cur = it.str(TOPICS); if (unreadable(cur)) return@edit; val count = Topics.fromJson(cur).size; if (count >= Topics.MAX_TOPICS) return@edit; it[TOPICS] = Topics.append(cur, t); at = count }
            n = at   /* only after the write went through: a disk-full write must not look like an added topic */
        }
        return n
    }
    suspend fun addPreset(ds: DataStore<Preferences>, name: String, p: com.ytfocus.app.inject.Preset) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.addPreset(cur, name, p) } }
    }
    /** true when the edit was written; false when the store refused it (the editor says so in one line). */
    suspend fun updateTopicById(ds: DataStore<Preferences>, id: String, f: (Topic) -> Topic): Boolean =
        guardedOr("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.replaceById(cur, id, f) } }
    suspend fun updateTopic(ds: DataStore<Preferences>, index: Int, f: (Topic) -> Topic) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.replaceAt(cur, index, f) } }
    }
    suspend fun removeTopic(ds: DataStore<Preferences>, index: Int) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.removeAt(cur, index) } }
    }
    /** Removes the topic with this id; returns where it was (for Undo), or -1 when it was not there or the stored topics are unreadable. */
    suspend fun removeTopicById(ds: DataStore<Preferences>, id: String): Int {
        var at = -1
        guarded("edit") {
            var found = -1
            ds.edit { val cur = it.str(TOPICS); if (unreadable(cur)) return@edit; found = Topics.indexOfId(cur, id); if (found >= 0) it[TOPICS] = Topics.removeById(cur, id) }
            at = found   /* only after the write went through: no Undo for a delete that did not happen */
        }
        return at
    }
    suspend fun insertTopic(ds: DataStore<Preferences>, index: Int, t: Topic) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.insertAt(cur, index, t) } }
    }
    suspend fun removeTopicIfEmptyById(ds: DataStore<Preferences>, id: String, defaultName: String, altDefault: String = defaultName) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.removeIfEmptyById(cur, id, defaultName, altDefault) } }
    }
    suspend fun removeTopicIfEmpty(ds: DataStore<Preferences>, index: Int, defaultName: String, altDefault: String = defaultName) {
        guarded("edit") { ds.edit { val cur = it.str(TOPICS); if (!unreadable(cur)) it[TOPICS] = Topics.removeIfEmpty(cur, index, defaultName, altDefault) } }
    }
    /** true when the list was written; false when the store refused it (the page says so in one line). */
    suspend fun setKeywords(ds: DataStore<Preferences>, text: String): Boolean =
        guardedOr("edit") { ds.edit { it[KEYWORDS] = com.ytfocus.app.inject.KeywordText.clamp(text) } }

    /** true when the list was written; false when the store refused it (the page says so in one line). */
    suspend fun setWhitelist(ds: DataStore<Preferences>, text: String): Boolean =
        guardedOr("edit") { ds.edit { it[WHITELIST] = com.ytfocus.app.inject.KeywordText.clamp(text) } }
    /** true when the choice was written; false when the store refused it (Home says so in one line). */
    suspend fun setWantOn(ds: DataStore<Preferences>, value: Boolean): Boolean =
        guardedOr("edit") { ds.edit { it[WANT_ON] = value } }
    /* ---------- backup and restore (data/SettingsBackup.kt, data/SettingsBackupIo.kt) ---------- */

    /** Everything a backup carries, read from the store; null when the store cannot be read (a damaged file is replaced by the
        corruption handler first, so this is a real I/O failure, not a torn file). [language] comes from L10n: it lives in its own
        SharedPreferences file because attachBaseContext reads it before the store opens. */
    suspend fun snapshot(ds: DataStore<Preferences>, language: String?): BackupSettings? {
        val map = runCatching { ds.data.first() }.getOrNull()?.asMap() ?: return null
        val toggles = HashMap<String, Boolean>(Config.TOGGLE_FIELDS.size * 2)
        for (f in Config.TOGGLE_FIELDS) toggles[f] = (map[booleanPreferencesKey(f)] as? Boolean) ?: Config.valueOf(Config(), f)
        /* topics JSON that cannot be read exports as none rather than as a half list; the file on disk is left as it is (see unreadable()) */
        return BackupSettings(toggles, (map[KEYWORDS] as? String).orEmpty(), Topics.parse(map[TOPICS] as? String) ?: emptyList(), language, map[WANT_ON] as? Boolean)
    }

    /** Replaces every stored setting in ONE transaction: a write that fails leaves the previous settings whole (DataStore writes a
        temp file and renames it), so an import is all or nothing. Returns false when the write failed. */
    suspend fun applyBackup(ds: DataStore<Preferences>, s: BackupSettings): Boolean {
        var ok = false
        guarded("restore") {
            ds.edit { p ->
                /* every toggle is written, including the ones at their default: a restore replaces the settings, it does not merge them */
                for (f in Config.TOGGLE_FIELDS) p[booleanPreferencesKey(f)] = s.toggles[f] ?: Config.valueOf(Config(), f)
                p[KEYWORDS] = com.ytfocus.app.inject.KeywordText.clamp(s.keywords)
                p[TOPICS] = Topics.toJson(s.topics)
                if (s.wantOn != null) p[WANT_ON] = s.wantOn
                p[SCHEMA_KEY] = STORED_SCHEMA
            }
            ok = true   /* only after the write went through */
        }
        return ok
    }

    /** Back to a fresh install: every toggle at its default, no keywords, no topics. The filter switch (WANT_ON) is kept: resetting
        the settings must not stop the filter behind the user's back. The language is L10n's and is reset by the screen. */
    suspend fun resetSettings(ds: DataStore<Preferences>): Boolean {
        var ok = false
        guarded("reset") {
            ds.edit { p -> val want = p[WANT_ON]; p.clear(); if (want != null) p[WANT_ON] = want; p[SCHEMA_KEY] = STORED_SCHEMA }
            ok = true
        }
        return ok
    }


    /** null = the user never chose (a fresh install: setup finishing counts as "on"); false = the user pressed Stop.
        A read failure is "off": a damaged file must not start the filter behind the user's back. */
    suspend fun wantOn(ds: DataStore<Preferences>): Boolean? =
        runCatching { ds.data.first()[WANT_ON] }.getOrElse { false }

    /** true when the switch was written; false for an unknown field or a refused write (the page says so in one line). */
    suspend fun setToggle(ds: DataStore<Preferences>, field: String, value: Boolean): Boolean {
        if (field !in Config.TOGGLE_FIELDS) return false   /* no junk keys in the file */
        return guardedOr("edit") { ds.edit { it[booleanPreferencesKey(field)] = value } }
    }
}

object Settings {
    fun configFlow(ctx: Context): Flow<Config> = SettingsStore.configFlow(ctx.dataStore)
    fun configFlowStrict(ctx: Context): Flow<Config> = SettingsStore.configFlowStrict(ctx.dataStore)

    /** Keywords typed by the user (without topic keywords). */
    fun rawKeywordsFlow(ctx: Context): Flow<List<String>> = SettingsStore.rawKeywordsFlow(ctx.dataStore)

    fun rawWhitelistFlow(ctx: Context): Flow<List<String>> = SettingsStore.rawWhitelistFlow(ctx.dataStore)

    /** Topics as stored (not folded into the filter lists), for the editor. */
    fun topicsFlow(ctx: Context): Flow<List<Topic>> = SettingsStore.topicsFlow(ctx.dataStore)

    /** Each edit reads the stored list inside the DataStore transaction, so a screen with a stale list cannot overwrite other topics. */
    suspend fun addTopic(ctx: Context, t: Topic): Int = SettingsStore.addTopic(ctx.dataStore, t)
    suspend fun addPreset(ctx: Context, name: String, p: com.ytfocus.app.inject.Preset) = SettingsStore.addPreset(ctx.dataStore, name, p)
    suspend fun updateTopicById(ctx: Context, id: String, f: (Topic) -> Topic): Boolean = SettingsStore.updateTopicById(ctx.dataStore, id, f)
    suspend fun updateTopic(ctx: Context, index: Int, f: (Topic) -> Topic) = SettingsStore.updateTopic(ctx.dataStore, index, f)
    suspend fun removeTopic(ctx: Context, index: Int) = SettingsStore.removeTopic(ctx.dataStore, index)
    suspend fun removeTopicById(ctx: Context, id: String): Int = SettingsStore.removeTopicById(ctx.dataStore, id)
    suspend fun insertTopic(ctx: Context, index: Int, t: Topic) = SettingsStore.insertTopic(ctx.dataStore, index, t)
    suspend fun removeTopicIfEmptyById(ctx: Context, id: String, defaultName: String, altDefault: String = defaultName) = SettingsStore.removeTopicIfEmptyById(ctx.dataStore, id, defaultName, altDefault)
    suspend fun removeTopicIfEmpty(ctx: Context, index: Int, defaultName: String, altDefault: String = defaultName) = SettingsStore.removeTopicIfEmpty(ctx.dataStore, index, defaultName, altDefault)
    suspend fun setKeywords(ctx: Context, text: String): Boolean = SettingsStore.setKeywords(ctx.dataStore, text)

    suspend fun setWhitelist(ctx: Context, text: String): Boolean = SettingsStore.setWhitelist(ctx.dataStore, text)
    suspend fun setToggle(ctx: Context, field: String, value: Boolean): Boolean = SettingsStore.setToggle(ctx.dataStore, field, value)
    suspend fun setWantOn(ctx: Context, value: Boolean): Boolean = SettingsStore.setWantOn(ctx.dataStore, value)
    suspend fun wantOn(ctx: Context): Boolean? = SettingsStore.wantOn(ctx.dataStore)

    /* Backup and restore: the document is built and checked in SettingsBackup, the files in SettingsBackupIo, the write here. */
    internal suspend fun backupSnapshot(ctx: Context): BackupSettings? = SettingsStore.snapshot(ctx.dataStore, L10n.current(ctx))
    internal suspend fun applyBackup(ctx: Context, s: BackupSettings): Boolean = SettingsStore.applyBackup(ctx.dataStore, s)
    internal suspend fun resetSettings(ctx: Context): Boolean = SettingsStore.resetSettings(ctx.dataStore)
}
