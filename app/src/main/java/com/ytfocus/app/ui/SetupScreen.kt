package com.ytfocus.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.security.KeyChain
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.colorResource
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ytfocus.app.R
import com.ytfocus.app.proxy.CaInstall
import com.ytfocus.app.proxy.Certs
import com.ytfocus.app.proxy.isCaInstalled
import com.ytfocus.app.vpn.UiStart
import com.ytfocus.app.vpn.YtVpnService

private const val PREFS = "ytf_setup"
private const val DONE = "done"

/** The answer without the CA scan: true when the wizard was finished, false when the filter never ran (nothing to migrate), null when only the scan (heavy: run it on IO) can tell. */
fun setupDoneFast(ctx: Context): Boolean? {
    val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (com.ytfocus.app.vpn.SafePrefs.bool(p, DONE, false)) return true
    return if (SetupFlow.hasRun(ctx)) null else false
}

fun isSetupDone(ctx: Context): Boolean {
    val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    if (com.ytfocus.app.vpn.SafePrefs.bool(p, DONE, false)) return true
    /* an upgrade from a version without the wizard flag: CA installed and the filter ran before */
    /* the CA scan (file load, first-run key generation, every system CA) only matters when the filter ran before: read the cheap flag first */
    val ran = SetupFlow.hasRun(ctx)
    if (ran && SetupFlow.shouldMigrate(false, isCaInstalled(ctx), ran)) {
        p.edit().putBoolean(DONE, true).apply()
        return true
    }
    return false
}

/** Which CA-install step list fits this device (OEM path first, then API-level menu depth). */
internal fun caStepsRes(sdk: Int, manufacturer: String?, brand: String?): Int = when {
    CaInstall.isHonor(manufacturer, brand) -> R.string.ca_steps_honor
    CaInstall.needsMoreSecuritySettings(sdk) -> R.string.setup_cert_steps_14
    else -> R.string.setup_cert_steps
}

private fun markSetupDone(ctx: Context) {
    ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply()
    SetupFlow.finishSkips(ctx)   /* the wizard is over: the skips it took are spent, the notification one becomes "already asked" */
}

private fun notifOk(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
    ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun batteryOk(ctx: Context) =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

/** Saves the CA where the system installer can pick it up and opens the right Settings page. */
private suspend fun openCertInstall(ctx: Context, onExportFailed: () -> Unit, installer: (Intent) -> Unit) {
    val settings = CaInstall.needsSettingsFlow(Build.VERSION.SDK_INT)
    val prep = prepareCaInstall(ctx, settings)   /* on IO: key generation and the Downloads write */
    if (settings) {
        if (!prep.exported) onExportFailed()   /* a line on the screen, not a Toast (gone before the user is back) */
        ctx.startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
    } else {
        installer(KeyChain.createInstallIntent().apply {
            putExtra(KeyChain.EXTRA_CERTIFICATE, prep.cert.encoded)
            putExtra(KeyChain.EXTRA_NAME, "YTFocus CA")
        })
    }
}

@Composable
fun SetupScreen(finish: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val running by YtVpnService.isRunning.collectAsState()
    val serviceError by YtVpnService.lastError.collectAsState()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    /* notification permission, certificate store and battery state are read off Main on every resume; the first frame uses the last result,
       and nothing is drawn before the very first read (no wrong step flashed) */
    var snap by remember { mutableStateOf(SetupReads.last) }
    LaunchedEffect(tick) { snap = withContext(Dispatchers.IO) { SetupReads.read(ctx) } }
    val first = snap ?: return
    val notif = first.notif
    val cert = first.cert
    val battery = first.battery
    /* first run: Certs(...).caCert generates the key (RSA-2048); read it off the main thread */
    val caFile by androidx.compose.runtime.produceState(initialValue = CaInstall.FILE_PREFIX + ".pem") {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CaInstall.fileNameOrGeneric { Certs(ctx.applicationContext).caCert } }
    }
    var skippedBattery by rememberSaveable { mutableStateOf(false) }
    var skippedNotif by rememberSaveable { mutableStateOf(false) }
    var certFallback by rememberSaveable { mutableStateOf(false) }
    var skippedCert by rememberSaveable { mutableStateOf(false) }   /* step 2 exit: an MDM or no-lock-screen device cannot install the CA; Home then says the certificate is needed */
    var certFailed by rememberSaveable { mutableStateOf(false) }
    var exportFailed by rememberSaveable { mutableStateOf(false) }
    var vpnDenied by rememberSaveable { mutableStateOf(false) }
    var vpnDeniedCount by rememberSaveable { mutableStateOf(0) }
    var notifDeniedCount by rememberSaveable { mutableStateOf(0) }
    var vpnFailed by rememberSaveable { mutableStateOf(false) }
    fun startVpn() {
        try { ContextCompat.startForegroundService(ctx, Intent(ctx, YtVpnService::class.java).setAction(YtVpnService.ACTION_START)); vpnFailed = false }
        catch (_: Exception) { vpnFailed = true }
    }

    val askNotif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) notifDeniedCount++; tick++ }
    val certLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { tick++ }
    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val granted = ConsentPolicy.of(res.resultCode) == ConsentResult.GRANTED
        if (granted) vpnDenied = false else { vpnDenied = true; vpnDeniedCount++ }
        if (granted)
            startVpn()
        tick++
    }

    // step: 1 both permissions (notifications, then the battery exemption), 2 certificate, 3 VPN
    /* a skip made in an earlier session is on disk (SetupReads): the wizard used to ask the same question again after a reopen */
    LaunchedEffect(skippedNotif) { if (skippedNotif) SetupFlow.markSkipped(ctx, SetupFlow.Skip.NOTIF) }
    LaunchedEffect(skippedBattery) { if (skippedBattery) SetupFlow.markSkipped(ctx, SetupFlow.Skip.BATTERY) }
    LaunchedEffect(skippedCert) { if (skippedCert) SetupFlow.markSkipped(ctx, SetupFlow.Skip.CERT) }
    val step = SetupFlow.stepFor(notif, cert, running, battery,
        skippedBattery || first.skipBattery, skippedNotif || first.skipNotif, skippedCert || first.skipCert)
    /* three screens, one button each: once the filter runs the wizard marks setup done and leaves, so there is no Finish screen */
    if (step == SetupFlow.DONE) {
        LaunchedEffect(Unit) { withContext(Dispatchers.IO) { markSetupDone(ctx) }; finish() }
        return
    }

    SetupBody(
        step = step,
        needNotif = !notif && !skippedNotif,
        caFile = caFile,
        showCaSteps = CaInstall.needsSettingsFlow(Build.VERSION.SDK_INT) || certFallback,
        caStepsRes = caStepsRes(Build.VERSION.SDK_INT, Build.MANUFACTURER, Build.BRAND),
        onAllow = { runCatching { askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) } },
        onCert = {
            scope.launch {
                certFailed = false; exportFailed = false
                try { openCertInstall(ctx, { exportFailed = true }) { certLauncher.launch(it) } }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) {
                    // No installer for the direct intent (some OEM builds): fall back to Settings and show the steps.
                    certFallback = true; certFailed = true
                    try { ctx.startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) } catch (_: Exception) {}
                }
            }
        },
        onVpn = {
            vpnDenied = false
            val prep = runCatching { VpnService.prepare(ctx) }.getOrNull()
            if (prep != null) UiStart.call({ vpnLauncher.launch(prep) }, { vpnFailed = true })
            else startVpn()
        },
        onBattery = {
            // App info first: its Battery page has "Unrestricted" (the same page the Home note opens).
            // If it cannot open, the Battery optimization list is the weaker second choice.
            val uri = android.net.Uri.parse("package:" + ctx.packageName)
            val opened = runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }.isSuccess ||
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }.isSuccess
            if (!opened) skippedBattery = true
        },
        onSkip = { when { step == SetupFlow.NOTIF -> if (!notif && !skippedNotif) skippedNotif = true else skippedBattery = true; step == SetupFlow.CERT -> skippedCert = true; else -> skippedBattery = true } },
        onFinish = { scope.launch(Dispatchers.IO) { markSetupDone(ctx); withContext(Dispatchers.Main) { finish() } } },
        vpnDenied = deniedStillShown(vpnDenied, running), vpnDeniedCount = vpnDeniedCount, vpnFailed = vpnFailed,
        notifDeniedCount = notifDeniedCount,
        onNotifSettings = {
            /* the system stops asking after two refusals: the only way left is the app's notification page in Settings */
            val uri = android.net.Uri.parse("package:" + ctx.packageName)
            val opened = runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }.isSuccess
            if (!opened) runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }
        },
        certFailed = certFailed, exportFailed = exportFailed,
        serviceError = setupServiceError(step, serviceError, localShown = vpnFailed, localError = deniedStillShown(vpnDenied, running) || vpnFailed),
        onGetBrowser = {
            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.android.chrome"))) }
            catch (_: Exception) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.android.chrome"))) } catch (_: Exception) {} }
        },
        onVpnSettings = { openVpnSettings { ctx.startActivity(Intent(it)) } }
    )
}

/** Pure view of the wizard: one step per screen. Split out so a Compose test can render every step. */
@Composable
internal fun SetupBody(
    step: Int, caFile: String, showCaSteps: Boolean, caStepsRes: Int,
    onAllow: () -> Unit, onCert: () -> Unit, onVpn: () -> Unit, onBattery: () -> Unit,
    onSkip: () -> Unit, onFinish: () -> Unit, vpnDenied: Boolean = false,
    vpnDeniedCount: Int = 0, vpnFailed: Boolean = false, onVpnSettings: () -> Unit = {},
    serviceError: Int? = null, onGetBrowser: () -> Unit = {}, certFailed: Boolean = false, exportFailed: Boolean = false,
    notifDeniedCount: Int = 0, onNotifSettings: () -> Unit = {}, needNotif: Boolean = true
) {
    /* step 1 carries both permissions: notifications first, the battery exemption once notifications are granted */
    val titleRes = when (step) {
        SetupFlow.NOTIF -> if (needNotif) R.string.setup_t1 else R.string.setup_t4
        SetupFlow.CERT -> R.string.setup_t2
        SetupFlow.VPN -> R.string.setup_t3
        else -> R.string.setup_t5
    }
    val bodyRes = when (step) {
        SetupFlow.NOTIF -> if (needNotif) R.string.setup_b1 else R.string.setup_b4
        SetupFlow.CERT -> R.string.setup_b2
        SetupFlow.VPN -> R.string.setup_b3
        else -> R.string.setup_b5
    }
    PageScaffold(stringResource(titleRes)) {
        // progress: four 4 dp bars, ink up to the current step. Sits right under the title so it
        // stays at the same place on every step (it used to follow the content and jump 330 px).
        val progressSpoken = stringResource(R.string.setup_step_of, minOf(step, SetupFlow.STEPS), SetupFlow.STEPS)
        Row(Modifier.fillMaxWidth().testTag("wizard_progress").semantics(mergeDescendants = true) { stateDescription = progressSpoken }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..SetupFlow.STEPS) Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp))
                .background(colorResource(if (n <= step) R.color.ink else R.color.rule)))
        }
        /* a new step: the step text is one polite live region; the progress bar speaks the step progress aloud */
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(stringResource(bodyRes), size = HexTokens.BodySp, muted = true, lines = Int.MAX_VALUE)
        }
        /* A step changed from the keyboard (Enter/Space/D-pad on a button) hands focus to the new step's first button; the pressed button leaves the screen and focus would be lost. Touch and TalkBack swipes send no key event here, so they see no ring and no focus move. */
        val primary = remember { FocusRequester() }
        var keyUsed by remember { mutableStateOf(false) }
        LaunchedEffect(step) { if (keyUsed) runCatching { primary.requestFocus() } }
        Column(Modifier.fillMaxWidth().focusRequester(primary).onPreviewKeyEvent { keyUsed = true; false }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (step) {
            1 -> {
                /* one screen for both permissions: the single button asks for whichever is still missing */
                if (needNotif) BigButton(stringResource(R.string.setup_allow)) { onAllow() }
                else BigButton(stringResource(R.string.setup_allow_unrestricted)) { onBattery() }
                // After two refusals Android stops asking: Open settings is the way back, Not now still leaves the step.
                if (notifDeniedCount >= 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Action(stringResource(R.string.setup_open_settings)) { onNotifSettings() }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Action(stringResource(R.string.setup_skip)) { onSkip() }
                }
                /* the battery exemption is the optional one, and skipping it is not free: Doze can pause the filter while the screen is off.
                   Measured on the rig 2026-12-14: Not now here leaves the app off the deviceidle whitelist. */
                if (!needNotif) Label(stringResource(R.string.setup_skip_battery_note), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp))
            }
            2 -> {
                BigButton(stringResource(R.string.setup_open_settings)) { onCert() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    /* the skip label says what skipping costs: without the CA the filter runs and YouTube is not filtered */
                    Action(stringResource(R.string.setup_skip_cert)) { onSkip() }
                }
                Label(stringResource(R.string.setup_skip_cert_note), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp))
                if (certFailed) Label(stringResource(R.string.cert_install_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                if (exportFailed) Label(stringResource(R.string.cert_export_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                if (showCaSteps) {
                    Label(stringResource(R.string.cert_admin_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                        mod = Modifier.padding(horizontal = 16.dp))
                    Label(stringResource(caStepsRes, caFile), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                        mod = Modifier.padding(horizontal = 16.dp))
                }
                /* a browser reads the Android trust store when its process starts: measured on the rig 2026-12-14, the first page opened
                   right after the CA install was not filtered (css=0) and the same page after a force-stop was (css=1). Saying it here is
                   cheaper than a permission that kills other apps' processes. */
                Label(stringResource(R.string.setup_browser_restart_note), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp))
            }
            3 -> {
                BigButton(stringResource(R.string.setup_start)) { onVpn() }
                /* the system dialog was refused: say so; the same button asks again */
                if (vpnDenied) {
                    Label(stringResource(R.string.vpn_denied), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                        mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Action(stringResource(R.string.vpn_try_again)) { onVpn() }
                    }
                    if (vpnDeniedCount >= 2) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Action(stringResource(R.string.setup_vpn_settings)) { onVpnSettings() }
                    }
                }
                /* the service refused to start (no browser, unreadable certificate): say why, and offer the store when it is the browser */
                if (serviceError != null) {
                    Label(stringResource(serviceError), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                        mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    if (browserMissingAction(serviceError)) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Action(stringResource(R.string.browser_get)) { onGetBrowser() }
                    }
                }
                if (vpnFailed) Label(stringResource(R.string.vpn_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                    mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
                /* A device where the tunnel cannot come up (another VPN holds it, a policy blocks it, establish returns null) must not
                   trap the user on this step: Not now finishes the setup, and Home keeps the big Turn on button and the same error line.
                   Only after a refusal or a failed start, so the normal path stays "turn it on". */
                if (vpnDenied || vpnFailed || serviceError != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Action(stringResource(R.string.setup_skip)) { onFinish() }
                }
            }
            else -> BigButton(stringResource(R.string.setup_finish)) { onFinish() }
        }
        }
    }
}

/** The refusal line is stale once the filter runs (the user granted VPN elsewhere, e.g. system settings). A new attempt clears the flag itself. */
internal fun deniedStillShown(denied: Boolean, running: Boolean): Boolean = denied && !running

/** The service's start error to show on the wizard's VPN step. The wizard already has its own denied and failed lines, so those are not repeated. */
internal fun setupServiceError(step: Int, lastErrorId: Int?, localShown: Boolean, localError: Boolean = false): Int? = when {
    step != SetupFlow.VPN || lastErrorId == null -> null
    /* a refusal or a failed start the user just saw on this screen wins over an older service error (same rule as Home's startErrorLine) */
    localError -> null
    lastErrorId == R.string.vpn_denied -> null
    lastErrorId == R.string.vpn_failed && localShown -> null
    else -> lastErrorId
}

/** What the Setup steps need from the system; [read] does the work and must run on Dispatchers.IO. [last] is null until the first read. */
internal object SetupReads {
    data class Snap(val notif: Boolean, val cert: Boolean, val battery: Boolean,
        val skipNotif: Boolean = false, val skipBattery: Boolean = false, val skipCert: Boolean = false)
    @Volatile var last: Snap? = null
    fun read(ctx: Context): Snap = Snap(notifOk(ctx), isCaInstalled(ctx), batteryOk(ctx),
        SetupFlow.skipped(ctx, SetupFlow.Skip.NOTIF), SetupFlow.skipped(ctx, SetupFlow.Skip.BATTERY), SetupFlow.skipped(ctx, SetupFlow.Skip.CERT)).also { last = it }
}
