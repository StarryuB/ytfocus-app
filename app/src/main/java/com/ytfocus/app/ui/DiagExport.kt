package com.ytfocus.app.ui

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore

/**
 * Writes the diagnostics text to Downloads/<fileName> (text/plain), next to the CA export and with the same rule: a file whose
 * write failed is removed instead of being left behind empty. Downloads is where a phone's share sheet finds it afterwards, so
 * the user can attach it to a bug report without the app choosing a target app for them.
 */
internal fun exportDiagToDownloads(ctx: Context, fileName: String, text: String): Boolean {
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, "text/plain")
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
    }
    val cr = ctx.contentResolver
    return writeExport({ cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }, { cr.openOutputStream(it) },
        { cr.delete(it, null, null) }, text.toByteArray(Charsets.UTF_8))
}
