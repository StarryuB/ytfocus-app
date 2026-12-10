package com.ytfocus.app.ui

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.ytfocus.app.proxy.CaInstall
import java.security.cert.X509Certificate

/**
 * Writes the CA to Downloads/YTFocus-CA-<hash>.pem (hash = start of the CA fingerprint). Removes our
 * earlier copies first (any YTFocus-CA*.pem), so a stale CA is not left to pick. If the delete is
 * refused (copies owned by an older install), the hash in the name still tells them apart.
 */
internal fun exportCaToDownloads(ctx: Context, cert: X509Certificate): Boolean {
    val fileName = CaInstall.fileName(cert)
    val cr = ctx.contentResolver
    val base = CaInstall.FILE_PREFIX
    runCatching {
        cr.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
            "${MediaStore.Downloads.DISPLAY_NAME} LIKE ?", arrayOf("$base%.pem"), null
        )?.use { c ->
            while (c.moveToNext()) {
                val uri = android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
                runCatching { cr.delete(uri, null, null) }
            }
        }
    }
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
        put(MediaStore.Downloads.MIME_TYPE, "application/x-pem-file")
        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
    }
    return writeExport({ cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }, { cr.openOutputStream(it) },
        { cr.delete(it, null, null) }, CaInstall.pem(cert).toByteArray())
}

/** Creates the entry with [insert], writes [bytes] into the stream from [opener]. True only when all bytes were written. */
internal fun <U : Any> writeExport(insert: () -> U?, opener: (U) -> java.io.OutputStream?, delete: (U) -> Unit, bytes: ByteArray): Boolean {
    val uri = runCatching { insert() }.getOrNull() ?: return false
    val ok = runCatching {
        val out = opener(uri) ?: return@runCatching false
        out.use { it.write(bytes) }
        true
    }.getOrDefault(false)
    /* a half-made entry (no stream, or the write failed) would stay in Downloads as an empty or cut YTFocus-CA-*.pem that Settings lists as a CA file */
    if (!ok) runCatching { delete(uri) }
    return ok
}
