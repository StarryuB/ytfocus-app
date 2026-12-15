package com.ytfocus.app.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import com.ytfocus.app.proxy.CaInstall
import com.ytfocus.app.proxy.Certs
import java.security.cert.X509Certificate

/** The CA and whether its file was written to Downloads ([exported] is true when no file is needed). */
internal class CaInstallPrep(val cert: X509Certificate, val exported: Boolean)

/**
 * Opens Android's certificate page: the deepest exported Settings page this device answers
 * (Android 13+ only, one tap saved), else the public Security settings page. The nested actions are
 * not public API, so an unresolved one is skipped before anything is started; a start that still
 * fails falls back to the public page.
 */
internal fun certSettingsAction(ctx: Context): String {
    val pm = ctx.packageManager
    return CaInstall.certSettingsAction(Build.VERSION.SDK_INT) { a ->
        runCatching { pm.resolveActivity(Intent(a), 0) != null }.getOrDefault(false)
    }
}

/**
 * Opens the page and says whether it is the nested one: the steps differ, because the nested page
 * already lists "Encryption & credentials" and the plain Security page does not.
 */
internal fun openCertSettings(ctx: Context): Boolean {
    val action = certSettingsAction(ctx)
    try { ctx.startActivity(Intent(action)); return action != CaInstall.SECURITY_SETTINGS_ACTION }
    catch (_: Exception) {
        runCatching { ctx.startActivity(Intent(CaInstall.SECURITY_SETTINGS_ACTION)) }
        return false
    }
}

/** Loads (first run: makes) the CA and, for the Settings flow, writes the file to Downloads. Blocking work, so it runs on IO; the caller shows the result on Main. Throws when the CA cannot be made. */
internal suspend fun prepareCaInstall(ctx: Context, exportFile: Boolean): CaInstallPrep =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val app = ctx.applicationContext
        val cert = Certs(app).caCert
        CaInstallPrep(cert, if (exportFile) exportCaToDownloads(app, cert) else true)
    }
