package com.ytfocus.app.ui

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.produceState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ytfocus.app.proxy.caDaysLeft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.security.KeyChain
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ytfocus.app.R
import com.ytfocus.app.proxy.CaInstall
import com.ytfocus.app.proxy.Certs

/** The expiry date as words, no abbreviated month ("8 tháng 12, 2026", not "8 thg 12, 2026"): TalkBack reads the line out. */
internal fun caExpiryDate(daysLeft: Int, nowMillis: Long, locale: java.util.Locale): String =
    java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG, locale).format(java.util.Date(nowMillis + daysLeft * 86_400_000L))

/** True when the expiry could not be read: Int.MAX_VALUE (old fallback) or Int.MIN_VALUE (CA_DAYS_UNKNOWN). */
internal fun caExpiryUnknown(daysLeft: Int): Boolean = daysLeft == Int.MAX_VALUE || daysLeft == Int.MIN_VALUE

@Composable
fun CertScreen(back: () -> Unit,
               /* tests only: fixed values replace the real certificate-store, expiry and pause reads; null = read them */
               installedOverride: Boolean? = null, daysOverride: Int? = null, pausedOverride: Boolean? = null) {
    val ctx = LocalContext.current
    /* the install runs in another activity (Android 11+: system Settings, no result): re-read the store on every resume; produceState keeps the old value while it re-reads */
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val installer = rememberLauncherForActivityResult(StartActivityForResult()) { tick++ }
    val needsSettingsFlow = CaInstall.needsSettingsFlow(Build.VERSION.SDK_INT)
    var failed by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    var exportFailed by rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /* same state as Home: caNote(installed, days, paused); the store scan runs off the UI thread */
    val installed by produceState<Boolean?>(installedOverride, tick) { if (installedOverride == null) value = withContext(Dispatchers.IO) { com.ytfocus.app.proxy.isCaInstalledOrNull(ctx.applicationContext) } }
    val daysLeft by produceState<Int?>(daysOverride, tick) { if (daysOverride == null) value = withContext(Dispatchers.IO) { caDaysLeft(ctx.applicationContext) } }
    val paused = pausedOverride ?: com.ytfocus.app.proxy.CaTrustState.paused
    val state = com.ytfocus.app.proxy.caNote(installed, daysLeft ?: Int.MAX_VALUE, paused)

    PageScaffold(stringResource(R.string.cert_title), back) {
        /* one status line at the top: only when something needs attention */
        val line = when (state) {
            com.ytfocus.app.proxy.CaNote.MISSING -> stringResource(R.string.home_cert_missing)
            com.ytfocus.app.proxy.CaNote.PAUSED -> stringResource(R.string.home_cert_paused)
            com.ytfocus.app.proxy.CaNote.EXPIRING -> if (caExpired(daysLeft ?: 0)) stringResource(R.string.home_cert_expired) else nbspAfterNumber(androidx.compose.ui.res.pluralStringResource(R.plurals.home_cert_expiring, maxOf(daysLeft ?: 0, 0), maxOf(daysLeft ?: 0, 0)))
            else -> null
        }
        if (line != null) Label(line, size = HexTokens.NoteSp, muted = false, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Label(stringResource(R.string.cert_body), size = HexTokens.BodySp, muted = true, lines = Int.MAX_VALUE)
        Label(stringResource(R.string.cert_remove), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        /* expiry line: a date, or "unknown" when it cannot be read (Int.MAX_VALUE today, Int.MIN_VALUE once CA_DAYS_UNKNOWN lands) */
        daysLeft?.let { d ->
            Label(
                if (caExpiryUnknown(d)) stringResource(R.string.cert_expiry_unknown)
                else stringResource(R.string.cert_expires, caExpiryDate(d, System.currentTimeMillis(), java.util.Locale.forLanguageTag(com.ytfocus.app.L10n.current(androidx.compose.ui.platform.LocalContext.current)))),
                size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
        BigButton(stringResource(
            if (installed == true && state == com.ytfocus.app.proxy.CaNote.NONE) R.string.cert_reinstall
            else if (needsSettingsFlow) R.string.cert_install_settings else R.string.cert_install)) {
            scope.launch {
                exportFailed = false
                try {
                    val prep = prepareCaInstall(ctx, needsSettingsFlow)
                    if (needsSettingsFlow) {
                        // Android 11+ cannot install a CA by intent: export the PEM, open Security settings.
                        if (!prep.exported) exportFailed = true   /* a line on the screen, not a Toast */
                        ctx.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                    } else {
                        val intent = KeyChain.createInstallIntent().apply {
                            putExtra(KeyChain.EXTRA_CERTIFICATE, prep.cert.encoded)
                            putExtra(KeyChain.EXTRA_NAME, "YTFocus CA")
                        }
                        installer.launch(intent)
                    }
                    failed = false
                } catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (e: Exception) { failed = true; com.ytfocus.app.proxy.SwallowLog.w("CertScreen.install", e) }
            }
        }
        if (failed) Label(stringResource(R.string.cert_install_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (exportFailed) Label(stringResource(R.string.cert_export_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (needsSettingsFlow) {
            Label(stringResource(R.string.cert_admin_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
            if (CaInstall.cromiteNeedsUserCertFlag { p -> runCatching { ctx.packageManager.getPackageInfo(p, 0) }.isSuccess })
                Label(stringResource(R.string.cert_cromite_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
            /* once per screen: a CA that cannot be created is not retried (RSA keygen) on every recompose */
            val caFile by androidx.compose.runtime.produceState(initialValue = CaInstall.FILE_PREFIX + ".pem") {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CaInstall.fileNameOrGeneric { Certs(ctx.applicationContext).caCert } }
            }
            Label(stringResource(caStepsRes(Build.VERSION.SDK_INT, Build.MANUFACTURER, Build.BRAND), caFile), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp))
        }
    }
}
