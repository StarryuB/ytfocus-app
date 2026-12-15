package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ytfocus.app.L10n
import com.ytfocus.app.R
import com.ytfocus.app.data.BackupOutcome
import com.ytfocus.app.data.BackupProblem
import com.ytfocus.app.data.SettingsBackup
import com.ytfocus.app.data.SettingsBackupIo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Backup card on the Language page: save every setting to one file, load a file back (from this
 * build or an older one), and reset everything to defaults.
 *
 * The card lives in its own file so the Language page keeps the row order and the one live region
 * that its audits pin (tools/settings-order-test.js, tools/settings-rows-states.js). The result line
 * is a polite live region, so TalkBack says what the tap did without the user hunting for it.
 *
 * Import replaces every setting; SettingsBackupIo writes what is being replaced to Downloads first,
 * so the previous settings can be brought back by loading that file. Reset asks for a second tap:
 * the row says "Confirm reset" until it is pressed again.
 */
@Composable
fun BackupCard(pick: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    /* saved: a rotation keeps the result line; it is text, so it survives the recreate a language change does */
    var note by rememberSaveable { mutableStateOf("") }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult   /* Back from the picker: nothing happens, no line */
        scope.launch(Dispatchers.IO) {
            val out = SettingsBackupIo.import(ctx.applicationContext, uri)
            withContext(Dispatchers.Main) {
                note = backupNote(ctx, out)
                /* a file from another language switches the app with the settings it carried: pick() sets L10n and recreates,
                   and the line above comes back with it (it is saved) */
                val lang = (out as? BackupOutcome.Imported)?.language
                if (lang != null && lang != L10n.current(ctx)) pick(lang)
            }
        }
    }
    if (note.isNotEmpty()) BackupNote(note)
    Card {
        Entry(stringResource(R.string.backup_export), value = "", action = {
            scope.launch(Dispatchers.IO) {
                val out = SettingsBackupIo.export(ctx.applicationContext)
                withContext(Dispatchers.Main) { note = backupNote(ctx, out) }
            }
        })
        RuleLine()
        Entry(stringResource(R.string.backup_import), value = "", action = { importer.launch(arrayOf("*/*")) })
        RuleLine()
        Entry(if (confirmReset) stringResource(R.string.backup_reset_confirm) else stringResource(R.string.backup_reset),
            note = if (confirmReset) stringResource(R.string.backup_reset_note) else null,
            value = "",
            action = {
                if (!confirmReset) { confirmReset = true } else {
                    confirmReset = false
                    scope.launch(Dispatchers.IO) {
                        val out = SettingsBackupIo.reset(ctx.applicationContext)
                        withContext(Dispatchers.Main) {
                            note = backupNote(ctx, out)
                            /* the language is part of what a reset resets: L10n lives outside the store */
                            if (out is BackupOutcome.Reset && L10n.current(ctx) != "en") pick("en")
                        }
                    }
                }
            })
    }
}

/** The line a tap leaves on the page: its own card, a polite live region so TalkBack reads it, never cut to one line. */
@Composable
internal fun BackupNote(note: String) {
    Card(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Label(note, size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
    }
}

/** The result line for one outcome, in the language the page is in now. A restore that put some settings back at
 *  their defaults says so with the count: a silent partial restore looks like a clean one. */
internal fun backupNote(ctx: Context, out: BackupOutcome): String = when (out) {
    is BackupOutcome.Exported -> ctx.getString(R.string.backup_exported, out.fileName)
    is BackupOutcome.Imported -> {
        val head = if (out.fromSchema < SettingsBackup.SCHEMA) ctx.getString(R.string.backup_imported_old, out.fromSchema)
        else ctx.getString(R.string.backup_imported)
        val missing = if (out.missingToggles.isEmpty()) ""
        else " " + ctx.getString(R.string.backup_imported_missing, out.missingToggles.size)
        val cut = if (out.topicsCutFrom > out.topics) " " + ctx.getString(R.string.backup_imported_topics_cut, out.topics, out.topicsCutFrom)
        else ""
        head + missing + cut
    }
    BackupOutcome.Reset -> ctx.getString(R.string.backup_reset_done)
    is BackupOutcome.Failed -> when (out.problem) {
        BackupProblem.NotJson, BackupProblem.NotYtfocus, BackupProblem.NoSchema -> ctx.getString(R.string.backup_import_failed)
        BackupProblem.FutureSchema -> ctx.getString(R.string.backup_import_newer)
        BackupProblem.Damaged -> ctx.getString(R.string.backup_import_damaged)
        BackupProblem.TooLarge -> ctx.getString(R.string.backup_import_too_large)
        BackupProblem.WriteFailed -> ctx.getString(R.string.backup_export_failed)
    }
}
