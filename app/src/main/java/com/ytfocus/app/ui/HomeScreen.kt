package com.ytfocus.app.ui

import com.ytfocus.app.vpn.NotifTargets
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.net.VpnService
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.ytfocus.app.L10n
import com.ytfocus.app.Languages
import com.ytfocus.app.Numbers
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.proxy.CaTrustState
import com.ytfocus.app.proxy.caDaysLeft
import com.ytfocus.app.proxy.caNote
import com.ytfocus.app.proxy.isCaInstalledOrNull
import com.ytfocus.app.vpn.AlwaysOn
import com.ytfocus.app.vpn.PrivateDnsMode
import com.ytfocus.app.vpn.StopPolicy
import com.ytfocus.app.vpn.UiStart
import com.ytfocus.app.vpn.YtVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val TOGGLE_LABELS = listOf(
    "hideShorts" to R.string.t_hideShorts,
    "hideHome" to R.string.t_hideHome,
    "hideSidebar" to R.string.t_hideSidebar,
    "hideRecommended" to R.string.t_hideRecommended,
    "hideComments" to R.string.t_hideComments,
    "hideChat" to R.string.t_hideChat,
    "hideEndscreen" to R.string.t_hideEndscreen,
    "hideEndcards" to R.string.t_hideEndcards,
    "hideMixes" to R.string.t_hideMixes,
    "hideMerch" to R.string.t_hideMerch,
    "hidePlaylist" to R.string.t_hidePlaylist,
    "hideFundraiser" to R.string.t_hideFundraiser,
    "hideVideoInfo" to R.string.t_hideVideoInfo,
    "hideHeader" to R.string.t_hideHeader,
    "hideNotifications" to R.string.t_hideNotifications,
    "hideInapt" to R.string.t_hideInapt,
    "hideExplore" to R.string.t_hideExplore,
    "hideMoreFromYouTube" to R.string.t_hideMoreFromYouTube,
    "hideSubscriptions" to R.string.t_hideSubscriptions,
    "hideInaptShelves" to R.string.t_hideInaptShelves,
    "hideActionBar" to R.string.t_hideActionBar,
    "hideChannelBar" to R.string.t_hideChannelBar,
    "hideDescription" to R.string.t_hideDescription,
    "hideCommentAvatars" to R.string.t_hideCommentAvatars,
    "redirectHomeToSubs" to R.string.t_redirectHomeToSubs,
    "disableAutoplay" to R.string.t_disableAutoplay,
    "disableAnnotations" to R.string.t_disableAnnotations,
    "filterComments" to R.string.t_filterComments,
    "showOnChannels" to R.string.t_showOnChannels
)

/* Blocks page grouping: each caption is a Section header; fields are keys of TOGGLE_LABELS, kept in label order */
internal val TOGGLE_GROUPS = listOf(
    R.string.blocks_group_feed to listOf("hideShorts", "hideHome", "hideInapt", "hideInaptShelves", "hideExplore", "hideMoreFromYouTube", "hideSubscriptions", "redirectHomeToSubs"),
    R.string.blocks_group_watch to listOf("hideSidebar", "hideRecommended", "hideEndscreen", "hideEndcards", "hideMixes", "hidePlaylist", "hideVideoInfo", "hideActionBar", "hideChannelBar", "hideDescription", "disableAutoplay", "disableAnnotations"),
    R.string.blocks_group_comments to listOf("hideComments", "hideCommentAvatars", "filterComments", "hideChat"),
    R.string.blocks_group_promos to listOf("hideMerch", "hideFundraiser"),
    R.string.blocks_group_app to listOf("hideHeader", "hideNotifications", "showOnChannels"))

/** Home number next to Blocks: every switch the Blocks page shows, not only hide*. */
internal fun enabledToggleCount(config: Config): Int =
    TOGGLE_LABELS.count { Config.valueOf(config, it.first) && !Config.isIgnored(config, it.first) }

/** The "Get Chrome" action shows only for the browser-missing error (YtVpnService.lastError holds an R.string id). */
internal fun browserMissingAction(lastErrorId: Int?): Boolean = lastErrorId == R.string.browser_missing

/** Home note for Android Private DNS: only the hostname (strict) mode needs one. */
internal fun privateDnsNote(mode: PrivateDnsMode): Int? =
    if (mode == PrivateDnsMode.STRICT) R.string.home_private_dns_strict else null

@Composable
fun HomeScreen(openBlocks: () -> Unit, openKeywords: () -> Unit, openTopics: () -> Unit, openBrowsers: () -> Unit = {}, openCert: () -> Unit, openSettings: () -> Unit, openStatus: () -> Unit = {},
               openWhitelist: () -> Unit = {},
               /* tests only: fixed values replace the real certificate-store and Private DNS reads; null = read them as always */
               caInstalledOverride: Boolean? = null, caDaysOverride: Int? = null, privateDnsOverride: PrivateDnsMode? = null) {
    val ctx = LocalContext.current
    /* the app language, once per composition: the Home rows format their counts and name the language with it */
    val langTag = L10n.current(ctx)
    /* coming back from a page: the row that opened it takes focus (keyboard and switch users do not restart from the top) */
    val backTo = remember { LastOpened.take() }
    val backFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { if (backTo != null) runCatching { backFocus.requestFocus() } }
    val startFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    fun rowFocus(k: String) = if (backTo == k) Modifier.focusRequester(backFocus) else Modifier
    val isRunning by YtVpnService.isRunning.collectAsState()
    /* the tun loop, not the service's start flag: "the filter is on" must mean packets are actually read */
    val tunUp by YtVpnService.tunUp.collectAsState()
    val vpnError by YtVpnService.lastError.collectAsState()
    val config by remember(ctx) { Settings.configFlow(ctx) }.collectAsState(initial = Config())
    val rawKw by remember(ctx) { Settings.rawKeywordsFlow(ctx) }.collectAsState(initial = emptyList())
    val rawWhite by remember(ctx) { Settings.rawWhitelistFlow(ctx) }.collectAsState(initial = emptyList())
    val topics by remember(ctx) { Settings.topicsFlow(ctx) }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var denied by rememberSaveable { mutableStateOf(false) }
    /* null = not checked yet; the store scan (~135 certs) runs off the UI thread on every resume */
    /* saveable: a rotation recreates the screen, and a plain remember would start at "not checked" and drop the certificate row until the scan answers again */
    var certInstalled by rememberSaveable { mutableStateOf<Boolean?>(caInstalledOverride) }
    var caDays by rememberSaveable { mutableStateOf(caDaysOverride ?: Int.MAX_VALUE) }
    var notifOn by remember { mutableStateOf(HomeReads.last.notifOn) }
    var browserCount by remember { mutableStateOf(HomeReads.last.browsers) }
    /* CaTrustState.paused reads the clock: keep a Compose state copy, refreshed on resume and every 5 s, or the PAUSED note would not appear/disappear */
    var pausedNow by remember { mutableStateOf(CaTrustState.paused) }
    var alwaysOn by remember { mutableStateOf(HomeReads.last.alwaysOn) }
    var proxyHits by remember { mutableStateOf(com.ytfocus.app.vpn.ProxyWatch.count) }
    var echHits by remember { mutableStateOf(com.ytfocus.app.vpn.EchWatch.count) }
    var privateDns by remember { mutableStateOf(privateDnsOverride ?: HomeReads.last.dns) }
    var armed by remember { mutableStateOf(HomeReads.last.armed) }
    var down by remember { mutableStateOf(HomeReads.last.down) }
    var bgRestricted by remember { mutableStateOf(HomeReads.last.bgRestricted) }
    var filtersBad by remember { mutableStateOf(HomeReads.last.filtersBad) }
    var restrictBackgroundStatus by remember { mutableStateOf(HomeReads.last.restrictBg) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, ev ->
            if (ev == Lifecycle.Event.ON_RESUME) {
                val g = HomeReads.begin()
                scope.launch(Dispatchers.IO) { val r = HomeReads.read(ctx, YtVpnService.isRunning.value, g) ?: return@launch; alwaysOn = r.alwaysOn; if (privateDnsOverride == null) privateDns = r.dns; armed = r.armed; down = r.down; bgRestricted = r.bgRestricted; restrictBackgroundStatus = r.restrictBg; notifOn = r.notifOn; filtersBad = r.filtersBad; browserCount = r.browsers }
                proxyHits = com.ytfocus.app.vpn.ProxyWatch.count
                echHits = com.ytfocus.app.vpn.EchWatch.count
                /* the error line says "install Chrome": once it is installed the line must go (the service only clears it on a new start) */
                scope.launch(Dispatchers.Default) { clearStaleStartErrorIfBrowserBack(ctx) }
                if (caInstalledOverride == null) scope.launch(Dispatchers.Default) {
                    val inst = isCaInstalledOrNull(ctx)   /* null: the store could not be read, keep what we knew */
                    val days = caDaysLeft(ctx)
                    if (!HomeReads.isCurrent(g)) return@launch   /* a newer resume started: its answer wins */
                    val was = certInstalled
                    certInstalled = CertScanState.update(inst, was)
                    /* only a store that went from "not installed" to "installed" ends the pause: any other pause cause stays */
                    if (inst != null && CaTrustState.justInstalled(was, inst) && CaTrustState.paused) CaTrustState.onCaInstalled()
                    pausedNow = CaTrustState.paused
                    caDays = days
                    val e2 = YtVpnService.lastError.value
                    if (staleStartError(e2, false, inst)) YtVpnService.lastError.compareAndSet(e2, null)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    /* FilterConfig is written by the service only (one read at start, then the strict follower): a screen pushing its own Config would apply the defaults of collectAsState(initial) and of a failed read */
    /* proof of filtering: re-read the proxy counters every 5 s while the filter runs */
    var evidence by remember { mutableStateOf(InjectEvidence.tracker.snapshot(System.currentTimeMillis())) }
    LaunchedEffect(isRunning) {
        /* only while the screen is started: the composition lives while the app is stopped, and the block runs again (one read first, then the delay) when the app comes back */
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isRunning) { evidence = InjectEvidence.tracker.snapshot(System.currentTimeMillis()); pausedNow = CaTrustState.paused; proxyHits = com.ytfocus.app.vpn.ProxyWatch.count; echHits = com.ytfocus.app.vpn.EchWatch.count; kotlinx.coroutines.delay(5_000) }
            pausedNow = CaTrustState.paused   /* the loop ended (Stop): read once more so the note does not stay on screen */
        }
    }

    /* armed, down, Always-on and the notification switch change while Home stays open (Stop, a failed restart, the shade): re-read on every filter change and every 5 s, off the main thread */
    LaunchedEffect(isRunning) {
        /* only while the screen is started: the composition lives while the app is stopped. Back in the foreground the block runs again (one read first, then the delay). */
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val l = kotlinx.coroutines.withContext(Dispatchers.IO) { HomeReads.light(ctx, isRunning) }
                alwaysOn = l.alwaysOn; armed = l.armed; down = l.down; notifOn = l.notifOn; browserCount = l.browsers
                delay(HomeReads.LIGHT_POLL_MS)
            }
        }
    }
    /* the list's Try again runs a refresh in the background: re-read until it is good (same rule as the Status page) */
    LaunchedEffect(filtersBad) {
        var tries = 0
        while (filtersBad && tries < FILTERS_POLL_MAX) { tries++; delay(2000); filtersBad = filtersBadAfter(refreshOk = filtersRefreshOk(com.ytfocus.app.inject.Filters.lastOutcome), stillProblem = HomeReads.filtersNow(ctx)); HomeReads.last = HomeReads.last.copy(filtersBad = filtersBad) }
    }
    /* the row leaves when the refresh works: focus that was on it moves to the main button, and the existing "Filters updated" text is spoken once (same rule as the Status page) */
    var retried by rememberSaveable { mutableStateOf(false) }
    var tryHeld by remember { mutableStateOf(false) }
    val filtersStillBad by rememberUpdatedState(filtersBad)
    val view = androidx.compose.ui.platform.LocalView.current
    val filtersUpdated = stringResource(R.string.filters_updated)
    LaunchedEffect(filtersBad) { if (!filtersBad && retried) { retried = false; if (tryHeld) runCatching { startFocus.requestFocus() }; tryHeld = false; view.announceForAccessibility(filtersUpdated) } }
    val serviceIntent = remember { Intent(ctx, YtVpnService::class.java).setAction(YtVpnService.ACTION_START) }
    var noDialog by rememberSaveable { mutableStateOf(false) }   /* this device has no VPN confirmation screen */
    var wantFailed by rememberSaveable { mutableStateOf(false) }   /* the remembered on/off could not be written */
    /* a start by another route (alert tap, system Always-on) ends an older refusal: after a later Stop it must not come back as "denied" */
    /* the user's choice is remembered here, from the real state, so a later app open can bring the filter back (AutoStart) */
    LaunchedEffect(isRunning) { if (isRunning) { denied = false; noDialog = false; if (!Settings.setWantOn(ctx, true)) wantFailed = true } }
    val vpnPerm = rememberLauncherForActivityResult(StartActivityForResult()) { res ->
        if (ConsentPolicy.of(res.resultCode) == ConsentResult.GRANTED) {
            denied = false
            UiStart.call({ ContextCompat.startForegroundService(ctx, serviceIntent) }, { YtVpnService.lastError.value = R.string.vpn_failed })
        } else denied = true
    }

    /* one start path for the big button and the retry after an error */
    val startFilter: () -> Unit = {
        denied = false; noDialog = false   /* a refusal from an earlier attempt is not this one (SetupScreen.onVpn does the same) */
        val prep = runCatching { VpnService.prepare(ctx) }.getOrNull()   /* a refusal here is not a crash: the start below reports consent missing */
        if (prep != null) UiStart.call({ vpnPerm.launch(prep) }, { noDialog = true }) else UiStart.call({ ContextCompat.startForegroundService(ctx, serviceIntent) }, { YtVpnService.lastError.value = R.string.vpn_failed })
    }
    /* a tap on a "turn it back on" alert: same path as the big button (lockdown or consent still go through the system dialog) */
    LaunchedEffect(NotifTargets.startRequested.value) { if (NotifTargets.takeStartRequest() && !isRunning) startFilter() }

    /* Hex keeps the status line inside the header block, with no block gap above it (HexSettings.kt 156-185), so Home
       hands it to PageScaffold as the line under the title instead of making it the first block of the page. */
    val caState = caNote(certInstalled, caDays, pausedNow)
    /* evidence lines come from InjectEvidence.notes (one rule), ordered by homeNotices */
    val notices = homeEvidenceNotices(isRunning, evidence, privateDns, caState, com.ytfocus.app.vpn.NotifNote.show(notifOn, isRunning))
    val statusLine = homeStatusLine(isRunning && tunUp, certInstalled, pausedNow, HomeNotice.NO_PAGES in notices, proxy = proxyHits > 0)
    val homeStatusSlot: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        // status line: 14 sp quiet, check icon when the filter runs (Hex home)
        /* the certificate store answers off the main thread: stay quiet until it has, so "on" is not read and then corrected */
        Row(Modifier.heightIn(min = 26.dp).semantics(mergeDescendants = true) { if (!(isRunning && certInstalled == null)) liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            if (statusLine == StatusLine.NEEDS_CERT) {
                Label("!", size = HexTokens.StatusSp, muted = false, lines = 1, mod = Modifier.clearAndSetSemantics { })
                Spacer(Modifier.width(4.dp))
            } else if (isRunning && statusLine != StatusLine.CHECKING) {
                Image(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp),
                    colorFilter = ColorFilter.tint(colorResource(R.color.quiet)))
                Spacer(Modifier.width(4.dp))
            }
            Label(stringResource(when (statusLine) { StatusLine.ON -> R.string.vpn_running; StatusLine.NEEDS_CERT -> R.string.vpn_cert_needed; StatusLine.ON_IDLE -> R.string.vpn_on_idle; StatusLine.CHECKING -> R.string.cert_state_checking; StatusLine.OFF -> R.string.vpn_stopped }),
                size = HexTokens.StatusSp, muted = true, lines = Int.MAX_VALUE)
        }
        /* the remembered on/off could not be written: said in one line, in a polite live region, under the status line */
        if (wantFailed) Label(stringResource(R.string.filter_state_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }

    PageScaffold("YTFocus", underTitle = homeStatusSlot) {
        val lockdownOff = com.ytfocus.app.vpn.LockdownNote.show(alwaysOn.lockdown, isRunning, armed, down)
        val stopViaSettings = isRunning && AlwaysOn.stopAction(alwaysOn) == AlwaysOn.StopAction.OPEN_VPN_SETTINGS
        BigButton(stringResource(if (stopViaSettings) R.string.stop_in_vpn_settings else if (isRunning) R.string.stop_filter else R.string.start_filter), mod = Modifier.focusRequester(startFocus)) {
            if (stopViaSettings) {
                openVpnSettings { ctx.startActivity(Intent(it)) }
            } else if (isRunning) {
                scope.launch { if (!Settings.setWantOn(ctx, false)) wantFailed = true }   /* Stop is a choice: a later app open must not turn it back on */
                val i = Intent(ctx, YtVpnService::class.java).setAction(YtVpnService.ACTION_STOP)
                UiStart.call({ if (StopPolicy.needsForegroundStart(isStop = true)) ContextCompat.startForegroundService(ctx, i) else ctx.startService(i) }, { })   /* a refused Stop leaves the filter on; Home still says Stop */
            } else startFilter()
        }
        /* one start-error line: a refusal and the service's own vpn_denied are the same line, and a running filter has none */
        val startError = startErrorLine(isRunning, denied, vpnError, noDialog)
        /* Retry goes away as soon as the attempt starts (the service clears the error): focus would be lost with it, so it goes to the main button, which then says Stop */
        var retryTapped by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(startError) { if (startError == null) { if (retryTapped) runCatching { startFocus.requestFocus() }; retryTapped = false } }
        startError?.let { Label(stringResource(it), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        /* every start error has a one-tap next step */
        if (startError == R.string.vpn_denied || errorAction(startError) == ErrorAction.RETRY) Action(stringResource(R.string.retry_action)) { retryTapped = true; startFilter() }
        if (errorAction(startError) == ErrorAction.OPEN_CERT) Action(stringResource(R.string.cert_reinstall)) { openCert() }
        /* no Chrome/Cromite: one tap to the store */
        if (errorAction(startError, lockdownOff) == ErrorAction.OPEN_VPN_SETTINGS) Action(stringResource(R.string.always_on_title)) { openVpnSettings { ctx.startActivity(Intent(it)) } }
        if (errorAction(startError, lockdownOff) == ErrorAction.GET_BROWSER) Action(stringResource(R.string.browser_get)) {
            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.android.chrome"))) }
            catch (_: Exception) { try { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=com.android.chrome"))) } catch (_: Exception) {} }
        }

        /* First run with no rule at all: nothing the app does can block a video, and until now nothing on Home said so.
           One row, the same shape as every other page-opening row, that opens the page where a rule is made. It leaves
           the moment a keyword, a topic or a kept channel exists. */
        val noRules = rawKw.none { it.isNotBlank() } && topics.isEmpty() && rawWhite.none { it.isNotBlank() }
        if (noRules) Card {
            Entry(stringResource(R.string.home_hint_no_rules), titleMuted = true,
                action = { LastOpened.key = "keywords"; openKeywords() })
        }

        /* Attention card: at most 2 rows, tier 1 before tier 2; the card is not composed when empty (no empty slot in the page rhythm) */
        val bg = com.ytfocus.app.vpn.BackgroundLimits.pick(bgRestricted, restrictBackgroundStatus, isRunning, armed)
        val pick = pickAttention(attentionSet(caState, lockdownOff, notices, bg, isRunning && proxyHits > 0, isRunning && echHits > 0, filtersBad), certExpired = caExpired(caDays))
        /* One row per item, as Hex does: when the attention card above already says it, the standing row below does not
           repeat it. The card's row stays the way in (same destination). Measured on 1.0: Home said the certificate twice,
           "Missing. Tap to install." above and "Needs attention" below (14/12/2026). */
        val certInCard = pick.rows.any { it == Attn.CERT_MISSING || it == Attn.CERT_UNTRUSTED || it == Attn.CERT_EXPIRING }
        val lockdownInCard = pick.rows.contains(Attn.LOCKDOWN_OFF)
        if (pick.rows.isNotEmpty()) Card {
            pick.rows.forEachIndexed { i, a ->
                if (i > 0) RuleLine()
                /* keyed by the item: a row that only shifts down when another appears keeps its identity and is not announced again */
                key(a) { AttentionLive(quiet = statusLine == StatusLine.NEEDS_CERT && (a == Attn.CERT_MISSING || a == Attn.CERT_UNTRUSTED)) { AttentionRow(a, caDays, evidence, privateDns, echHits, openCert, openStatus, onRetryFilters = { retried = true }, rowMod = Modifier.onFocusChanged { if (filtersStillBad) tryHeld = it.hasFocus }) } }
            }
            if (pick.more > 0) {
                RuleLine()
                Entry(stringResource(R.string.status_title), value = pluralStringResource(R.plurals.status_n_more, pick.more, pick.more), action = openStatus, trailingChevron = true)
            }
        }

        Card {
            val on = enabledToggleCount(config)
            Entry(stringResource(R.string.section_blocks), value = Numbers.count(langTag, on), action = { LastOpened.key = "blocks"; openBlocks() }, trailingChevron = true, mod = rowFocus("blocks"))
            RuleLine()
            Entry(stringResource(R.string.keywords_title), value = Numbers.count(langTag, rawKw.size), action = { LastOpened.key = "keywords"; openKeywords() }, trailingChevron = true, mod = rowFocus("keywords"))
            RuleLine()
            Entry(stringResource(R.string.whitelist_title), value = "${rawWhite.size}", action = { LastOpened.key = "whitelist"; openWhitelist() }, trailingChevron = true, mod = rowFocus("whitelist"))
            RuleLine()
            val onlyTopics = topics.count { it.enabled && it.show }
            Entry(stringResource(R.string.topics_title), value = if (onlyTopics > 0) stringResource(R.string.topics_only, onlyTopics) else Numbers.count(langTag, topics.count { it.enabled }), action = { LastOpened.key = "topics"; openTopics() }, trailingChevron = true, mod = rowFocus("topics"))
            RuleLine()
            /* how many installed browsers the filter covers: the picker's own count, so a row that says "2" opens a page with 2 switches on */
            /* the count comes from HomeReads: a PackageManager read never runs on Main (HomeColdStartTest) */
            Entry(stringResource(R.string.browsers_title), value = Numbers.count(langTag, browserCount), action = { LastOpened.key = "browsers"; openBrowsers() }, trailingChevron = true, mod = rowFocus("browsers"))
        }
        Card {
            /* the value is words, not a glyph: a "…" told the user nothing about whether the certificate is installed,
               and every other row on this page shows its value as text (font 2.0 audit, 2026-12-10) */
            val certStateRes = when {
                certInstalled == null -> R.string.cert_state_checking
                certInstalled == true && caNote(certInstalled, caDays, pausedNow) == CaNote.NONE -> R.string.cert_state_ok
                else -> R.string.cert_state_attention
            }
            /* hidden while the attention card shows it: the same fact twice on one screen is the one thing Hex never does */
            if (!certInCard) {
                Entry(stringResource(R.string.setup_cert),
                    value = stringResource(certStateRes),
                    state = stringResource(certStateRes),
                    action = { LastOpened.key = "cert"; openCert() }, trailingChevron = true, mod = rowFocus("cert"))
                RuleLine()
            }
            if (!lockdownInCard) {
                Entry(stringResource(R.string.always_on_title),
                    value = stringResource(if (alwaysOn.enabled) R.string.always_on_on else R.string.always_on_off),
                    action = { openVpnSettings { ctx.startActivity(Intent(it)) } }, trailingChevron = true)
                RuleLine()
            }
            val langName = stringResource(Languages.labelRes(langTag))
            Entry(stringResource(R.string.language), value = "$langName", action = { LastOpened.key = "settings"; openSettings() }, trailingChevron = true, mod = rowFocus("settings"))
        }
    }
}

@Composable
fun BlocksPage(back: () -> Unit, saveFailedNow: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by remember(ctx) { Settings.configFlow(ctx) }.collectAsState(initial = Config())
    /* the last switch said the write did not land: one line for the whole page, in a polite live region */
    var toggleFailed by rememberSaveable { mutableStateOf(saveFailedNow) }
    PageScaffold(stringResource(R.string.section_blocks), back) {
        /* first child: a switch anywhere on this page can fail, and the answer has to be on the first screen, not at
           the bottom of a page that scrolls past every group (measured: the last-child version was below the fold at
           1.0 on a 320 dp screen) */
        if (toggleFailed) Label(stringResource(R.string.toggle_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        TOGGLE_GROUPS.forEach { (captionRes, fields) ->
            Section(stringResource(captionRes)) {
                Card {
                    fields.forEachIndexed { i, field ->
                        if (i > 0) RuleLine()
                        val labelRes = TOGGLE_LABELS.first { it.first == field }.second
                        val ignored = Config.isIgnored(config, field)
                        val title = stringResource(labelRes)
                        val note = if (field == "redirectHomeToSubs" && config.redirectHomeToSubs) stringResource(R.string.t_redirectNote) else null
                        Toggle(title, note, Config.valueOf(config, field) && !ignored, enabled = !ignored, disabledReason = stringResource(R.string.t_ignored_reason),
                            label = if (note != null) "$title. $note" else title) { v ->
                            scope.launch { if (!Settings.setToggle(ctx, field, v)) toggleFailed = true }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KeywordsPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    /* the box that last took the cursor in this page: saved, so a rotation puts the cursor back where typing stopped.
       Declared before the first read so the value is restored on the first frame, not after the store answers. */
    val kwSlot = rememberSaveable { mutableStateOf(false) }
    val rawKw by remember(ctx) { Settings.rawKeywordsFlow(ctx) }.collectAsState(initial = null as List<String>?)
    var keywords by rememberSaveable(stateSaver = BoundedNullableStringSaver) { mutableStateOf<String?>(null) }
    /* debounce: a keystroke is not a DataStore write */
    /* kwCommitted: only text the IME has committed is written while typing; keywords holds the latest text (composing too) for leave */
    var kwCommitted by rememberSaveable(stateSaver = BoundedNullableStringSaver) { mutableStateOf<String?>(null) }
    /* the last write said it did not land: one short line under the box, in the same polite live region the over-limit note uses */
    var kwSaveFailed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(kwCommitted) {
        val k = kwCommitted ?: return@LaunchedEffect
        delay(300)
        kwSaveFailed = !Settings.setKeywords(ctx, k)
    }
    /* flush pending text so backing out inside the debounce window does not drop the last keystrokes */
    val leave: () -> Unit = { scope.launch { keywords?.let { if (!Settings.setKeywords(ctx, it)) kwSaveFailed = true }; back() } }
    /* Home or a recents swipe while the IME still composes the last word: that text is never "committed", so save it when the app stops, not only on Back */
    val stopOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(stopOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { kwCommitted = null; scope.launch(kotlinx.coroutines.NonCancellable) { keywords?.let { if (!Settings.setKeywords(ctx, it)) kwSaveFailed = true } } }   /* kwCommitted = null cancels the pending debounce: an older committed text must not overwrite this flush of the latest (composing) text; NonCancellable: on a recreate the composition is destroyed in the same task, before this posted write would run */
        }
        stopOwner.lifecycle.addObserver(obs)
        onDispose { stopOwner.lifecycle.removeObserver(obs) }
    }
    if (rawKw == null) {
        /* keep the frame and back button while the store reads, instead of a blank white flash */
        PageScaffold(stringResource(R.string.keywords_title), leave) {}
        return
    }
    var tfv by rememberSaveable(stateSaver = BoundedTextFieldValueSaver) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(rawKw!!.joinToString("\n"))) }
    /* the keyboard can cover the box at font 2.0 in landscape: cap the box to the space above it (96 = header 48 + top 8 + spacing 12 + bottom 16 + slack 12) and bring it into view on focus; the box scrolls inside itself. On a window that resizes for the keyboard the IME inset reads 0, so the free space is the smaller of the resized window height and the screen minus the IME inset; the cap engages only when the natural box cannot fit, so with the keyboard closed nothing changes */
    val kwBring = remember { BringIntoViewRequester() }
    val kwDensity = androidx.compose.ui.platform.LocalDensity.current
    val kwScreenDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp
    val kwImeDp = (WindowInsets.ime.getBottom(kwDensity) / kwDensity.density).toInt()
    val kwWinDp = (androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height / kwDensity.density).toInt()
    val kwFreeDp = minOf(kwWinDp, kwScreenDp - kwImeDp)
    val kwNaturalDp = (4 * (HexTokens.InputSp + HexTokens.LineExtraSp) * kwDensity.fontScale + 2 * HexTokens.FieldPadDp).toInt()
    val kwCapDp = (kwFreeDp - 96).coerceAtLeast(2 * (HexTokens.InputSp + HexTokens.LineExtraSp) + 2 * HexTokens.FieldPadDp)
    val kwCapOn = kwNaturalDp > kwFreeDp - 96
    var kwFocusedNow by remember { mutableStateOf(false) }
    val kwFocus = remember { FocusRequester() }
    /* One frame is not enough on a device: after a rotation the page is rebuilt and this box can attach a frame or two
       later, so the first request is lost. Ask again on each of at most 10 frames and stop the moment the cursor lands
       (the box brings itself into view on focus, so it is not left under the keyboard). */
    LaunchedEffect(Unit) {
        if (!kwSlot.value) return@LaunchedEffect
        repeat(10) {
            if (kwFocusedNow) return@LaunchedEffect
            androidx.compose.runtime.withFrameNanos { }
            if (!kwFocusedNow) runCatching { kwFocus.requestFocus() }
        }
    }
    PageScaffold(stringResource(R.string.keywords_title), leave) {
        Card {
            val kwValue = tfv.text
            val ink = colorResource(R.color.ink)
            Box(Modifier.focusRestorer()) {
            BasicTextField(
                value = tfv,
                onValueChange = { tfv = it; val (t, c) = ImeCommit.onValue(it); keywords = t; if (c) kwCommitted = t },
                minLines = 4,
                /* 2000 lines at font scale 2.0 would pass the 262143 px Constraints limit: the box scrolls inside itself */
                maxLines = 12,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (kwCapOn) Modifier.heightIn(max = kwCapDp.dp) else Modifier).bringIntoViewRequester(kwBring).onFocusChanged { if (it.isFocused) scope.launch { kwBring.bringIntoView() } }.fieldKeys(androidx.compose.ui.platform.LocalFocusManager.current).focusRequester(kwFocus).onFocusChanged { if (it.isFocused) { kwFocusedNow = true; kwSlot.value = true } },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = HexTokens.InputSp.sp, lineHeight = (HexTokens.InputSp + HexTokens.LineExtraSp).sp),
                cursorBrush = SolidColor(ink),
                /* padding inside the field so a tap anywhere in the card focuses it */
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().padding(vertical = HexTokens.FieldPadDp.dp)) {
                        if (kwValue.isEmpty()) Label(stringResource(R.string.keywords_hint), muted = true, lines = Int.MAX_VALUE)
                        field()
                    }
                }
            )
            }
        }
        if (kwSaveFailed) Label(stringResource(R.string.keywords_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        val kwText = remember(rawKw, keywords) { keywords ?: rawKw!!.joinToString("\n") }
        val kwOver = remember(kwText) { com.ytfocus.app.inject.KeywordText.overLimit(kwText) }
        if (kwOver) Label(nbspAfterNumbers(stringResource(R.string.kw_truncated, com.ytfocus.app.inject.KeywordText.MAX_LINES, com.ytfocus.app.inject.KeywordText.MAX_LINE_CHARS)), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        /* lint like the topic editor, capped at one line; the over-limit line above already covers length */
        KeywordWarnings(kwText, max = 1, includeOver = false)
        /* the long syntax note stays folded until the user taps the row. One row type, one rule: the fold row shows the same
           chevron as the topic editor's, and the open/closed state is read from state=, never from the glyph. */
        var helpOpen by rememberSaveable { mutableStateOf(false) }
        Card {
            Entry(stringResource(R.string.topic_syntax_title), value = "›",
                state = stringResource(if (helpOpen) R.string.a11y_expanded else R.string.a11y_collapsed), action = { helpOpen = !helpOpen })
        }
        if (helpOpen)
            Label(stringResource(R.string.keywords_help), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp))
    }
}

/** One notice as a quiet note line (Home shows one; the Status page shows all of them). */
@Composable
internal fun HomeNoticeLabel(n: HomeNotice, ev: InjectEvidence.Snapshot, dns: PrivateDnsMode) {
    when (n) {
        HomeNotice.NO_PAGES -> Label(stringResource(R.string.home_no_pages_warn), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.CANARY -> Label(stringResource(R.string.home_canary), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.PRIVATE_DNS -> privateDnsNote(dns)?.let { Label(stringResource(it), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        HomeNotice.NOTIF_OFF -> {
            val ctx = LocalContext.current
            /* tap opens this app's notification settings */
            val openNotifSettings = {
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                Unit
            }
            Label(stringResource(R.string.home_notifications_off), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,
                mod = Modifier.fillMaxWidth().spaceActivates(openNotifSettings).clickable(role = Role.Button, onClick = openNotifSettings)
                    .heightIn(min = 48.dp).padding(vertical = 4.dp))
        }
        HomeNotice.PAGES_FILTERED -> {
            /* a state read once a minute: the snapshot is equal between polls, so reading the clock in composition would freeze "N min ago" */
            val clockOwner = LocalLifecycleOwner.current
            val ago by produceState(maxOf(0, ((System.currentTimeMillis() - ev.lastPageAt) / 60_000L).toInt()), ev.lastPageAt) {
                /* started only: back from the background the clock is read first, then the delay */
                clockOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) { value = maxOf(0, ((System.currentTimeMillis() - ev.lastPageAt) / 60_000L).toInt()); kotlinx.coroutines.delay(30_000) }
                }
            }
            Label(pluralStringResource(R.plurals.home_pages_filtered, ev.pages, ev.pages, pluralStringResource(R.plurals.minutes_ago, ago, ago)), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
        HomeNotice.PAGE_SKIPPED -> Label(stringResource(R.string.status_page_skipped, ev.pageSkipped), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.JSON_SKIPPED -> Label(nbspAfterNumber(pluralStringResource(R.plurals.status_json_skipped, ev.skipped, ev.skipped)), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.DOH_BLOCKED -> Label(stringResource(R.string.status_doh_blocked, ev.dohBlocked) + "\n" + stringResource(R.string.status_doh_hint), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.SEL_STALE -> Label(pluralStringResource(R.plurals.status_selectors_stale, ev.selDead, ev.selDead), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        HomeNotice.CA -> {}
    }
}

/** Every Home note that does not fit the one line on Home (certificate notes stay on the certificate row). */
@Composable
fun StatusPage(back: () -> Unit, openCert: () -> Unit = {}) {
    val ctx = LocalContext.current
    val running by YtVpnService.isRunning.collectAsState()
    val vpnError by YtVpnService.lastError.collectAsState()
    val statusError = startErrorLine(running, false, vpnError)
    /* live: re-read on every resume and every 5 s (same state as Home, also while the filter is stopped) */
    var ev by remember { mutableStateOf(InjectEvidence.tracker.snapshot(System.currentTimeMillis())) }
    var dns by remember { mutableStateOf(HomeReads.last.dns) }
    var notifOn by remember { mutableStateOf(HomeReads.last.notifOn) }
    var certInstalled by rememberSaveable { mutableStateOf<Boolean?>(null) }   /* saveable: a rotation must not drop the certificate row until the scan answers again */
    var caDays by rememberSaveable { mutableStateOf(Int.MAX_VALUE) }
    var pausedNow by remember { mutableStateOf(CaTrustState.paused) }
    var lockdown by remember { mutableStateOf(HomeReads.last.alwaysOn.lockdown) }
    var bgRestricted by remember { mutableStateOf(HomeReads.last.bgRestricted) }
    var restrictBg by remember { mutableStateOf(HomeReads.last.restrictBg) }
    var armed by remember { mutableStateOf(HomeReads.last.armed) }
    var down by remember { mutableStateOf(HomeReads.last.down) }
    var ech by remember { mutableStateOf(com.ytfocus.app.vpn.EchWatch.count) }
    /* filtersProblem reads PackageManager and a file: off the main thread; the first read is awaited before "nothing to report" */
    var filtersBad by remember { mutableStateOf(HomeReads.last.filtersBad) }
    var filtersKnown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { filtersBad = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { HomeReads.filtersNow(ctx) }; filtersKnown = true }
    var proxyHits by remember { mutableStateOf(com.ytfocus.app.vpn.ProxyWatch.count) }
    val scope = rememberCoroutineScope()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) {
                ev = InjectEvidence.tracker.snapshot(System.currentTimeMillis()); ech = com.ytfocus.app.vpn.EchWatch.count; proxyHits = com.ytfocus.app.vpn.ProxyWatch.count
                val g = HomeReads.begin()
                scope.launch(Dispatchers.IO) { val r = HomeReads.read(ctx, running, g) ?: return@launch; dns = r.dns; filtersBad = r.filtersBad; lockdown = r.alwaysOn.lockdown; armed = r.armed; down = r.down; bgRestricted = r.bgRestricted; restrictBg = r.restrictBg; notifOn = r.notifOn; filtersKnown = true }
                scope.launch(Dispatchers.Default) { val i = isCaInstalledOrNull(ctx); val d = caDaysLeft(ctx); if (HomeReads.isCurrent(g)) { certInstalled = CertScanState.update(i, certInstalled); caDays = d; pausedNow = CaTrustState.paused } }
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    /* the filter-list row: after "retry" the refresh runs in the background, so re-read the result until it is good */
    /* a good refresh after "Try again" is spoken once; the row just disappears, so there is no text to read. Not on a stale cached "bad" state at page open (retried stays false). */
    var retried by rememberSaveable { mutableStateOf(false) }   /* saved: a rotation between the tap and the good refresh must not lose the focus move and the one announcement */
    /* the row goes away when the refresh works: focus that was still on it moves to Back (checked while the problem is still there, so the row leaving does not count as focus moving on) */
    val backFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var tryHeld by remember { mutableStateOf(false) }
    val filtersStillBad by rememberUpdatedState(filtersBad)
    val view = androidx.compose.ui.platform.LocalView.current
    val filtersUpdated = stringResource(R.string.filters_updated)
    LaunchedEffect(filtersBad) { if (!filtersBad && retried) { retried = false; if (tryHeld) runCatching { backFocus.requestFocus() }; tryHeld = false; view.announceForAccessibility(filtersUpdated) } }
    LaunchedEffect(filtersBad) {
        var tries = 0
        while (filtersBad && tries < FILTERS_POLL_MAX) { tries++; kotlinx.coroutines.delay(2000); filtersBad = filtersBadAfter(refreshOk = filtersRefreshOk(com.ytfocus.app.inject.Filters.lastOutcome), stillProblem = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { HomeReads.filtersNow(ctx) }); HomeReads.last = HomeReads.last.copy(filtersBad = filtersBad) }
    }
    /* same re-read as Home: armed, down, Always-on and notifications change while the page stays open */
    LaunchedEffect(running) {
        /* started only, same rule as the evidence loop below and the Home poll */
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val l = kotlinx.coroutines.withContext(Dispatchers.IO) { HomeReads.light(ctx, running) }
                lockdown = l.alwaysOn.lockdown; armed = l.armed; down = l.down; notifOn = l.notifOn
                delay(HomeReads.LIGHT_POLL_MS)
            }
        }
    }
    LaunchedEffect(running) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (running) { ev = InjectEvidence.tracker.snapshot(System.currentTimeMillis()); pausedNow = CaTrustState.paused; ech = com.ytfocus.app.vpn.EchWatch.count; proxyHits = com.ytfocus.app.vpn.ProxyWatch.count; kotlinx.coroutines.delay(5_000) }
        }
    }
    val notifOff = com.ytfocus.app.vpn.NotifNote.show(notifOn, running)
    val caState = caNote(certInstalled, caDays, pausedNow)
    val notices = homeEvidenceNotices(running, ev, dns, caState, notifOff)
    val bg = com.ytfocus.app.vpn.BackgroundLimits.pick(bgRestricted, restrictBg, running, armed)
    val lockdownOff = com.ytfocus.app.vpn.LockdownNote.show(lockdown, running, armed, down)
    val list = statusAttention(attentionSet(caState, lockdownOff, notices, bg, running && proxyHits > 0, running && ech > 0, filtersBad), certExpired = caExpired(caDays))
    PageScaffold(stringResource(R.string.status_title), back, backFocus) {
        statusError?.let { Label(stringResource(it), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (statusError == null && statusNone(list, if (filtersKnown) certInstalled else null)) Label(stringResource(R.string.status_none), size = HexTokens.BodySp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (statusCertFallback(list, if (filtersKnown) certInstalled else null)) Card { Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.cert_state_checking), action = openCert) }
        if (list.isNotEmpty()) Card {
            list.forEachIndexed { i, a ->
                if (i > 0) RuleLine()
                key(a) { AttentionLive(quiet = attnIsCounter(a)) { AttentionRow(a, caDays, ev, dns, ech, openCert, openStatus = {}, onRetryFilters = { retried = true }, rowMod = Modifier.onFocusChanged { if (filtersStillBad) tryHeld = it.hasFocus }) } }
            }
        }
    }
}

/** One row of the Home Attention card. Cert, Always-on and the system limits are tappable rows with a short note; evidence notes keep their full text. */
@Composable
private fun AttentionRow(a: Attn, caDays: Int, ev: InjectEvidence.Snapshot, dns: PrivateDnsMode, echCount: Int, openCert: () -> Unit, openStatus: () -> Unit, onRetryFilters: () -> Unit = {}, rowMod: Modifier = Modifier) {
    val ctx = LocalContext.current
    when (a) {
        Attn.CERT_MISSING -> Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.attn_cert_missing), action = openCert)
        Attn.CERT_UNTRUSTED -> Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.attn_cert_untrusted), action = openCert)
        Attn.CERT_EXPIRING -> Entry(stringResource(R.string.setup_cert), note = if (caExpired(caDays)) stringResource(R.string.attn_cert_expired) else nbspAfterNumber(pluralStringResource(R.plurals.attn_cert_expiring, maxOf(caDays, 0), maxOf(caDays, 0))), action = openCert)
        Attn.LOCKDOWN_OFF -> Entry(stringResource(R.string.always_on_title), note = stringResource(R.string.attn_lockdown),
            action = { openVpnSettings { ctx.startActivity(Intent(it)) } }, trailingChevron = true)
        Attn.BATTERY_LIMIT, Attn.DATA_SAVER -> {
            val battery = a == Attn.BATTERY_LIMIT
            Entry(stringResource(R.string.bg_title), note = stringResource(if (battery) R.string.attn_battery else R.string.attn_data_saver),
                action = {
                    val uri = android.net.Uri.parse("package:" + ctx.packageName)
                    val i = if (battery) Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
                        else Intent(android.provider.Settings.ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS, uri)
                    runCatching { ctx.startActivity(i) }
                })
        }
        Attn.PROXY -> Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Label(stringResource(R.string.attn_proxy), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE) }
        Attn.NO_PAGES -> Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.attn_no_pages), action = openCert)
        Attn.CANARY, Attn.PRIVATE_DNS, Attn.NOTIF_OFF -> {
            val n = when (a) { Attn.CANARY -> HomeNotice.CANARY; Attn.PRIVATE_DNS -> HomeNotice.PRIVATE_DNS; else -> HomeNotice.NOTIF_OFF }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { HomeNoticeLabel(n, ev, dns) }
        }
        Attn.FILTERS_FAILED -> Entry(stringResource(R.string.filters_title), note = stringResource(R.string.attn_filters_failed),
            action = { onRetryFilters(); com.ytfocus.app.inject.Filters.refresh(force = true) }, mod = rowMod)
        Attn.ECH -> Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Label(pluralStringResource(R.plurals.status_ech, echCount, echCount), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE) }
        Attn.PAGES_FILTERED, Attn.PAGE_SKIPPED, Attn.DOH_BLOCKED, Attn.JSON_SKIPPED -> {
            val n = when (a) { Attn.PAGE_SKIPPED -> HomeNotice.PAGE_SKIPPED; Attn.DOH_BLOCKED -> HomeNotice.DOH_BLOCKED; Attn.JSON_SKIPPED -> HomeNotice.JSON_SKIPPED; else -> HomeNotice.PAGES_FILTERED }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { HomeNoticeLabel(n, ev, dns) }
        }
    }
}

/** One polite live region per attention row: a change in one row is read alone, not with every row of the card. */
@Composable
private fun AttentionLive(quiet: Boolean = false, content: @Composable () -> Unit) {
    /* quiet: the status line already says it (cert missing), so this row is still readable and tappable but not announced again */
    Box(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { if (!quiet) liveRegion = LiveRegionMode.Polite }) { content() }
}

/** The Home row that opened a page: Home focuses it again on the way back (taken once). */
internal object LastOpened {
    var key: String? = null
    fun take(): String? { val k = key; key = null; return k }
}

/** Channel whitelist: only videos from the channels named here stay. Runs beside the hide rules, never instead of them;
    a card whose channel cannot be read is left alone (better a leak than hiding a channel the user wanted). */
@Composable
fun WhitelistPage(back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by remember(ctx) { Settings.configFlow(ctx) }.collectAsState(initial = com.ytfocus.app.inject.Config())
    val raw by remember(ctx) { Settings.rawWhitelistFlow(ctx) }.collectAsState(initial = null as List<String>?)
    var text by rememberSaveable(stateSaver = BoundedNullableStringSaver) { mutableStateOf<String?>(null) }
    var committed by rememberSaveable(stateSaver = BoundedNullableStringSaver) { mutableStateOf<String?>(null) }
    /* the last write said it did not land: one short line under the box, in a polite live region */
    var wlSaveFailed by rememberSaveable { mutableStateOf(false) }
    var wlSwitchFailed by rememberSaveable { mutableStateOf(false) }
    /* a keystroke is not a DataStore write */
    LaunchedEffect(committed) { val t = committed ?: return@LaunchedEffect; delay(300); wlSaveFailed = !Settings.setWhitelist(ctx, t) }
    val leave: () -> Unit = { scope.launch { text?.let { if (!Settings.setWhitelist(ctx, it)) wlSaveFailed = true }; back() } }
    if (raw == null) { PageScaffold(stringResource(R.string.whitelist_title), leave) {}; return }
    var tfv by rememberSaveable(stateSaver = BoundedTextFieldValueSaver) { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(raw!!.joinToString("\n"))) }
    PageScaffold(stringResource(R.string.whitelist_title), leave) {
        Card {
            val on = stringResource(R.string.t_whitelistOn)
            Toggle(on, stringResource(R.string.whitelist_on_note), config.whitelistOn, label = on + ". " + stringResource(R.string.whitelist_on_note)) { v ->
                scope.launch { if (!Settings.setToggle(ctx, "whitelistOn", v)) wlSwitchFailed = true }
            }
        }
        Card {
            val ink = colorResource(R.color.ink)
            BasicTextField(
                value = tfv,
                onValueChange = { tfv = it; val (t, c) = ImeCommit.onValue(it); text = t; if (c) committed = t },
                minLines = 4,
                maxLines = 12,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).fieldKeys(androidx.compose.ui.platform.LocalFocusManager.current),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false),
                textStyle = TextStyle(color = ink, fontFamily = inter, fontSize = HexTokens.InputSp.sp, lineHeight = (HexTokens.InputSp + HexTokens.LineExtraSp).sp),
                cursorBrush = SolidColor(ink),
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().padding(vertical = HexTokens.FieldPadDp.dp)) {
                        if (tfv.text.isEmpty()) Label(stringResource(R.string.whitelist_hint), muted = true, lines = Int.MAX_VALUE)
                        field()
                    }
                }
            )
        }
        if (wlSwitchFailed) Label(stringResource(R.string.toggle_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        if (wlSaveFailed) Label(stringResource(R.string.whitelist_save_failed), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        val shown = text ?: raw!!.joinToString("\n")
        val count = com.ytfocus.app.inject.KeywordText.lines(shown).count { it.isNotBlank() }
        Label(stringResource(R.string.whitelist_count, count), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Label(stringResource(R.string.whitelist_note), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp))
    }
}
