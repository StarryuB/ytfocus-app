package com.ytfocus.app.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.ytfocus.app.L10n
import com.ytfocus.app.inject.KeywordText
import com.ytfocus.app.proxy.SwallowLog
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** What one tap on the Backup card did, in the terms the screen shows. */
internal sealed class BackupOutcome {
    /** The file's name in Downloads. */
    data class Exported(val fileName: String) : BackupOutcome()
    /** [fromSchema] is the version of the file that was read (older than this build's [SettingsBackup.SCHEMA] after a migration).
     *  [missingToggles] names the toggles the file did not carry, so the screen can say how many went back to their
     *  defaults; [topicsCutFrom] is the topic count in the file when the app's own cap dropped some, 0 otherwise. */
    data class Imported(val fromSchema: Int, val toggles: Int, val keywords: Int, val topics: Int, val language: String?,
                        val missingToggles: List<String> = emptyList(), val topicsCutFrom: Int = 0) : BackupOutcome()
    object Reset : BackupOutcome()
    data class Failed(val problem: BackupProblem) : BackupOutcome()
}

/** What reading the picked file gave. */
internal sealed class PickedText {
    data class Ok(val text: String) : PickedText()
    object TooLarge : PickedText()
    object Unreadable : PickedText()
}

/**
 * The file side of backup and restore: the JSON document for the settings stored now, the file in
 * Downloads, the picked file read back, and the one call each for export, import and reset.
 *
 * Export writes Downloads/YTFocus-settings-<yyyyMMdd-HHmm>.json (the newest [KEEP] of our files are
 * kept, older ones are dropped). An import first writes what is being replaced to
 * Downloads/YTFocus-settings-before-import-<yyyyMMdd-HHmm>.json, so the previous settings can be
 * restored by importing that file: an import is undoable without a second feature.
 */
internal object SettingsBackupIo {
    const val PREFIX = "YTFocus-settings-"
    private const val BEFORE = PREFIX + "before-import-"
    /** Our files kept in Downloads. Older ones are dropped on every export. */
    const val KEEP = 6
    private val NAME_STAMP = Regex("(\\d{8}-\\d{4})")

    fun fileName(now: Long = System.currentTimeMillis()): String = "$PREFIX${stamp(now)}.json"
    fun beforeImportName(now: Long = System.currentTimeMillis()): String = "$BEFORE${stamp(now)}.json"

    private fun stamp(now: Long): String = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(now))

    /** The UTC instant the file was written, as the document says it. */
    fun exportedAt(now: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(now))

    fun appVersion(ctx: Context): String = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName.orEmpty() } catch (_: Throwable) { "" }

    /** The document for what is stored now; null when the store cannot be read. */
    suspend fun exportText(ctx: Context, now: Long = System.currentTimeMillis()): String? {
        val s = Settings.backupSnapshot(ctx) ?: return null
        return SettingsBackup.export(s, exportedAt(now), appVersion(ctx))
    }

    /** Writes the settings to Downloads and reports the file's name, or the problem. */
    suspend fun export(ctx: Context, now: Long = System.currentTimeMillis()): BackupOutcome {
        val text = exportText(ctx, now) ?: return BackupOutcome.Failed(BackupProblem.WriteFailed)
        val name = writeToDownloads(ctx, text, fileName(now)) ?: return BackupOutcome.Failed(BackupProblem.WriteFailed)
        return BackupOutcome.Exported(name)
    }

    /**
     * Reads [uri], migrates the document, writes the settings being replaced to Downloads, applies the
     * new ones and the file's language. Nothing is written when the file is refused: a bad file leaves
     * the install exactly as it was.
     */
    suspend fun import(ctx: Context, uri: Uri, now: Long = System.currentTimeMillis()): BackupOutcome {
        val text = when (val r = readPicked(ctx, uri)) {
            is PickedText.Ok -> r.text
            PickedText.TooLarge -> return BackupOutcome.Failed(BackupProblem.TooLarge)
            PickedText.Unreadable -> return BackupOutcome.Failed(BackupProblem.Damaged)
        }
        val read = SettingsBackup.read(text)
        if (read is BackupRead.Bad) return BackupOutcome.Failed(read.problem)
        val ok = read as BackupRead.Ok
        val s = ok.settings
        /* Best effort: a full disk must not stop the restore the user asked for. */
        runCatching {
            Settings.backupSnapshot(ctx)?.let { writeToDownloads(ctx, SettingsBackup.export(it, exportedAt(now), appVersion(ctx)), beforeImportName(now)) }
        }
        if (!Settings.applyBackup(ctx, s)) return BackupOutcome.Failed(BackupProblem.WriteFailed)
        s.language?.let { runCatching { L10n.set(ctx, it) } }
        return BackupOutcome.Imported(ok.schema, s.toggles.size, KeywordText.lines(s.keywords).size, s.topics.size, s.language,
            ok.missingToggles, ok.topicsCutFrom)
    }

    /** Back to defaults. The language is L10n's, outside the store: the screen resets it (see SettingsScreen). */
    suspend fun reset(ctx: Context): BackupOutcome =
        if (Settings.resetSettings(ctx)) BackupOutcome.Reset else BackupOutcome.Failed(BackupProblem.WriteFailed)

    /** [text] as Downloads/[name]; the name of the file written, or null when nothing was written. */
    fun writeToDownloads(ctx: Context, text: String, name: String): String? {
        val cr = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val written = com.ytfocus.app.ui.writeExport({ cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) },
            { cr.openOutputStream(it) }, { cr.delete(it, null, null) }, text.toByteArray(Charsets.UTF_8))
        if (!written) return null
        prune(cr)
        return name
    }

    /** Reads the picked document, at most [SettingsBackup.MAX_BYTES]: a huge file is refused before it is in memory. */
    fun readPicked(ctx: Context, uri: Uri): PickedText = try {
        val input = ctx.contentResolver.openInputStream(uri) ?: return PickedText.Unreadable
        input.use { ins ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = ins.read(buf)
                if (n < 0) break
                total += n
                if (total > SettingsBackup.MAX_BYTES) return PickedText.TooLarge
                out.write(buf, 0, n)
            }
            PickedText.Ok(out.toString("UTF-8"))
        }
    } catch (e: Throwable) { SwallowLog.w("backup read", e); PickedText.Unreadable }

    /** Keeps the newest [KEEP] of our files, by the stamp in the name; a file whose name has no stamp is dropped first. Never throws. */
    private fun prune(cr: ContentResolver) {
        runCatching {
            val rows = ArrayList<Pair<Long, String>>()
            cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
                "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?", arrayOf("$PREFIX%.json"), null)?.use { c ->
                while (c.moveToNext()) rows.add(c.getLong(0) to c.getString(1).orEmpty())
            }
            rows.sortedByDescending { NAME_STAMP.find(it.second)?.groupValues?.get(1) ?: "" }.drop(KEEP).forEach { (id, _) ->
                runCatching { cr.delete(android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id), null, null) }
            }
        }
    }
}
