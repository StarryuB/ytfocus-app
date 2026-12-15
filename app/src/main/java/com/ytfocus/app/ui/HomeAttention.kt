package com.ytfocus.app.ui

import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.BackgroundLimits

/** Things that can go on the Home "Attention" card. Tier 1 stops the filter now, tier 2 may degrade it, tier 3 is a plain fact (Status page only). A rejected filter list is tier 2: Try again must be reachable from Home. Order inside a tier is the declaration order. */
enum class Attn(val tier: Int) {
    CERT_MISSING(1), CERT_UNTRUSTED(1), LOCKDOWN_OFF(1),
    NO_PAGES(2), CANARY(2), CERT_EXPIRING(2), BATTERY_LIMIT(2), DATA_SAVER(2), PRIVATE_DNS(2), NOTIF_OFF(2), PROXY(2), FILTERS_FAILED(2),
    ECH(3), PAGES_FILTERED(3), PAGE_SKIPPED(3), DOH_BLOCKED(3), JSON_SKIPPED(3)
}

/** [rows]: at most [max] rows for the card, tier 1 before tier 2, then declaration order. [more]: tier 1 and 2 items that did not fit ("Status, N more"). Tier 3 never shows and never counts. */
data class AttentionPick(val rows: List<Attn>, val more: Int)

/** The tier of a row now: a certificate that is already past its end date stops the filter, so CERT_EXPIRING counts as tier 1 then. */
internal fun attnTier(a: Attn, certExpired: Boolean): Int = if (a == Attn.CERT_EXPIRING && certExpired) 1 else a.tier

internal fun pickAttention(active: Set<Attn>, max: Int = 2, certExpired: Boolean = false): AttentionPick {
    val shown = Attn.values().filter { it in active && attnTier(it, certExpired) < 3 }.sortedWith(compareBy({ attnTier(it, certExpired) }, { it.ordinal }))
    return AttentionPick(shown.take(max), maxOf(0, shown.size - max))
}

/** Home state to Attention items. CaNote.UNKNOWN stays on the Certificate page (it has no Home row). */
internal fun attentionSet(ca: CaNote, lockdownOff: Boolean, notices: List<HomeNotice>, bg: BackgroundLimits.Note, proxy: Boolean = false, ech: Boolean = false, filters: Boolean = false): Set<Attn> = buildSet {
    when (ca) { CaNote.MISSING -> add(Attn.CERT_MISSING); CaNote.PAUSED -> add(Attn.CERT_UNTRUSTED); CaNote.EXPIRING -> add(Attn.CERT_EXPIRING); CaNote.UNKNOWN, CaNote.NONE -> {} }
    if (lockdownOff) add(Attn.LOCKDOWN_OFF)
    notices.forEach {
        when (it) {
            HomeNotice.NO_PAGES -> add(Attn.NO_PAGES); HomeNotice.CANARY -> add(Attn.CANARY); HomeNotice.PRIVATE_DNS -> add(Attn.PRIVATE_DNS)
            HomeNotice.NOTIF_OFF -> add(Attn.NOTIF_OFF); HomeNotice.PAGES_FILTERED -> add(Attn.PAGES_FILTERED); HomeNotice.PAGE_SKIPPED -> add(Attn.PAGE_SKIPPED); HomeNotice.DOH_BLOCKED -> add(Attn.DOH_BLOCKED); HomeNotice.JSON_SKIPPED -> add(Attn.JSON_SKIPPED); HomeNotice.SEL_STALE -> {}; HomeNotice.CA -> {}
        }
    }
    if (proxy) add(Attn.PROXY)
    if (ech) add(Attn.ECH)
    if (filters) add(Attn.FILTERS_FAILED)
    when (bg) { BackgroundLimits.Note.BATTERY -> add(Attn.BATTERY_LIMIT); BackgroundLimits.Note.DATA_SAVER -> add(Attn.DATA_SAVER); BackgroundLimits.Note.NONE -> {} }
}

/** Everything the Status page lists: every active item of every tier, in tier then declaration order (Home shows at most 2). */
internal fun statusAttention(all: Set<Attn>, certExpired: Boolean = false): List<Attn> =
    Attn.values().filter { it in all }.sortedWith(compareBy({ attnTier(it, certExpired) }, { it.ordinal }))

/** Rows whose text is a counter or a clock: the Status page re-reads them every 5 s, so they are not live regions (TalkBack would speak every increment). */
internal fun attnIsCounter(a: Attn): Boolean = a == Attn.ECH || a == Attn.PAGES_FILTERED || a == Attn.PAGE_SKIPPED || a == Attn.DOH_BLOCKED || a == Attn.JSON_SKIPPED

/** What the tap next to a start error does: the error text is never a dead end. */
enum class ErrorAction { NONE, GET_BROWSER, OPEN_CERT, RETRY, OPEN_VPN_SETTINGS }
internal fun errorAction(lastErrorId: Int?, lockdownOff: Boolean = false): ErrorAction = when (lastErrorId) {
    com.ytfocus.app.R.string.vpn_failed -> ErrorAction.RETRY
    /* Android reset the VPN permission after a reboot: one tap opens the system dialog, so the line must carry the action */
    com.ytfocus.app.R.string.alert_consent_text -> ErrorAction.RETRY
    com.ytfocus.app.R.string.ca_failed -> ErrorAction.OPEN_CERT
    /* the network is blocked by lockdown: the store cannot open, VPN settings is the way out */
    com.ytfocus.app.R.string.browser_missing -> if (lockdownOff) ErrorAction.OPEN_VPN_SETTINGS else ErrorAction.GET_BROWSER
    else -> ErrorAction.NONE
}

/** A start error outlives its cause (YtVpnService.lastError is only cleared on a new start): browser_missing once a browser is installed, ca_failed once the store says the certificate is installed (null = unreadable, keep). */
internal fun staleStartError(lastErrorId: Int?, browserPresent: Boolean, caInstalled: Boolean?): Boolean = when (lastErrorId) {
    com.ytfocus.app.R.string.browser_missing -> browserPresent
    com.ytfocus.app.R.string.ca_failed -> caInstalled == true
    else -> false
}

/** ON_RESUME, off Main: a stale "install a browser" start error goes once a usable browser exists (the service clears lastError only on a new
    start). Lives here so HomeScreen.kt keeps no direct system read (HomeColdStartTest.homeScreenHasNoDirectSystemReads). */
internal fun clearStaleStartErrorIfBrowserBack(ctx: android.content.Context) {
    val e = com.ytfocus.app.vpn.YtVpnService.lastError.value
    if (staleStartError(e, com.ytfocus.app.vpn.Browsers.anyUsable(ctx.packageManager), null)) com.ytfocus.app.vpn.YtVpnService.lastError.compareAndSet(e, null)
}

/** The one start-error line Home and Status draw. A running filter has no start error. A refusal the user just made wins over an older service error (a refused consent never reaches the service, so its lastError is from an earlier attempt). The service also sets vpn_denied itself: same text, one line. */
internal fun startErrorLine(running: Boolean, denied: Boolean, lastErrorId: Int?, noDialog: Boolean = false): Int? = when {
    running -> null
    noDialog -> com.ytfocus.app.R.string.vpn_failed
    denied -> com.ytfocus.app.R.string.vpn_denied
    else -> lastErrorId
}

/** The certificate is already past its end date (not "expires in 0 days"). */
internal fun caExpired(daysLeft: Int): Boolean = daysLeft < 0 && daysLeft != com.ytfocus.app.proxy.CA_DAYS_UNKNOWN

/** The last filter-list download was rejected (a bad body). Offline is normal and says nothing. */
internal fun filtersFailed(o: com.ytfocus.app.inject.FilterUpdater.Outcome?): Boolean = o == com.ytfocus.app.inject.FilterUpdater.Outcome.REJECTED

/** No successful filter-list refresh for this long (counted from the install when there never was one). */
internal const val FILTERS_STALE_MS = 14L * 24 * 60 * 60 * 1000
internal fun filtersStale(lastSuccessMs: Long, installedMs: Long, now: Long): Boolean {
    val since = maxOf(lastSuccessMs, installedMs)
    return since in 1..now && now - since > FILTERS_STALE_MS
}

/** The Status row for the filter list: a rejected download, or no good refresh for 14 days. */
internal fun filtersProblem(ctx: android.content.Context, now: Long = System.currentTimeMillis()): Boolean {
    val installed = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).firstInstallTime }.getOrDefault(0L)
    return filtersFailed(com.ytfocus.app.inject.Filters.lastOutcome) || com.ytfocus.app.inject.Filters.emptyAfterInit() ||
        filtersStale(com.ytfocus.app.inject.Filters.lastSuccessMs(ctx), installed, now)
}

/** "Nothing to report" is only true once the certificate scan has answered: certInstalled null means not known yet. */
internal fun statusNone(rows: List<Attn>, certInstalled: Boolean?): Boolean = rows.isEmpty() && certInstalled != null

/** Status must not be an empty page: when the certificate scan never answers (or the first read is pending) and there is no row, the Certificate row stands in. */
internal fun statusCertFallback(rows: List<Attn>, certInstalled: Boolean?): Boolean = rows.isEmpty() && !statusNone(rows, certInstalled)

/** The filter-list row after a refresh: a good refresh clears it, otherwise it stays while the problem remains. */
/** The last background refresh ended with a good list (new or already current). */
internal fun filtersRefreshOk(o: com.ytfocus.app.inject.FilterUpdater.Outcome?): Boolean =
    o == com.ytfocus.app.inject.FilterUpdater.Outcome.UPDATED || o == com.ytfocus.app.inject.FilterUpdater.Outcome.UNCHANGED
/** The 2 s re-check after "retry" gives up after this many tries (30 s). */
internal const val FILTERS_POLL_MAX = 15
internal fun filtersBadAfter(refreshOk: Boolean, stillProblem: Boolean): Boolean = !refreshOk && stillProblem

/** Opens the system VPN settings; some devices have no such screen, so fall back to the main Settings. [start] gets an intent action. False when neither opened. */
internal fun openVpnSettings(start: (String) -> Unit): Boolean {
    if (runCatching { start("android.settings.VPN_SETTINGS") }.isSuccess) return true
    return runCatching { start(android.provider.Settings.ACTION_SETTINGS) }.isSuccess
}
