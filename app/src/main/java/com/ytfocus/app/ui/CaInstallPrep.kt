package com.ytfocus.app.ui

import android.content.Context
import com.ytfocus.app.proxy.Certs
import java.security.cert.X509Certificate

/** The CA and whether its file was written to Downloads ([exported] is true when no file is needed). */
internal class CaInstallPrep(val cert: X509Certificate, val exported: Boolean)

/** Loads (first run: makes) the CA and, for the Settings flow, writes the file to Downloads. Blocking work, so it runs on IO; the caller shows the result on Main. Throws when the CA cannot be made. */
internal suspend fun prepareCaInstall(ctx: Context, exportFile: Boolean): CaInstallPrep =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val app = ctx.applicationContext
        val cert = Certs(app).caCert
        CaInstallPrep(cert, if (exportFile) exportCaToDownloads(app, cert) else true)
    }
