package com.ytfocus.app.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.ytfocus.app.diag.DiagLog
import com.ytfocus.app.diag.DiagPage
import com.ytfocus.app.diag.DiagStats
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.vpn.YtVpnService

/**
 * Diagnostics: is the filter running, how many cards it hid on this page and in this run, which keyword blocked the last one,
 * how many sweeps ran and how long they took, and one button that writes a log to Downloads for a bug report.
 *
 * Everything shown comes from counters the page script already keeps (DiagStats): opening the page reads one object and re-reads
 * it once a second, so the screen costs the filter nothing. The override parameters are the test seams: DiagScreenTest renders a
 * fixed snapshot, DiagShotTest writes the PNG the PR shows.
 */
@Composable
fun DiagScreen(
    back: () -> Unit,
    snapshotOverride: DiagStats.Snapshot? = null,
    runningOverride: Boolean? = null,
    envOverride: DiagLog.Env? = null,
    exportOverride: ((String, String) -> Boolean)? = null) {
    val ctx = LocalContext.current
    val live by YtVpnService.isRunning.collectAsState()
    val running = runningOverride ?: live
    var snap by remember { mutableStateOf(snapshotOverride ?: DiagStats.snapshot(System.currentTimeMillis())) }
    /* the page's own clock for "12 s ago": the snapshot only changes when a beacon arrives, so a quiet page would freeze the age */
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var saved by rememberSaveable { mutableStateOf("") }   /* the file name written, or "" before the first tap */
    var failed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (snapshotOverride != null) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            snap = DiagStats.snapshot(now)
            kotlinx.coroutines.delay(1_000)
        }
    }
    val env = envOverride ?: remember(running) { diagEnv(ctx, running) }
    val blk = snap.block
    PageScaffold(stringResource(R.string.diag_title), back) {
        Card {
            /* a read-only row shows its value through `state` as well: Entry only draws a value when the row can act or state one */
            val filterText = stringResource(if (running) R.string.diag_running else R.string.diag_stopped)
            Entry(stringResource(R.string.diag_filter), value = filterText, state = filterText)
            RuleLine()
            val pages = snap.pages.toString()
            Entry(stringResource(R.string.diag_pages), value = pages, state = pages)
            RuleLine()
            val hidden = snap.hidden.toString()
            Entry(stringResource(R.string.diag_hidden), value = hidden, state = hidden,
                note = stringResource(R.string.diag_hidden_note, snap.hiddenKeyword, snap.hiddenToggle))
            RuleLine()
            val curText = snap.current?.let { pageName(it.page) } ?: stringResource(R.string.diag_none)
            Entry(stringResource(R.string.diag_current), value = curText, state = curText,
                note = snap.current?.let { stringResource(R.string.diag_current_note, it.hidden) })
            RuleLine()
            val recentText = if (snap.recent.isEmpty()) stringResource(R.string.diag_none)
                else snap.recent.map { pageName(it.page) + " " + it.hidden }.joinToString(" · ")
            Entry(stringResource(R.string.diag_recent), value = recentText, state = recentText)
            RuleLine()
            val sweeps = snap.sweeps.toString()
            Entry(stringResource(R.string.diag_sweeps), value = sweeps, state = sweeps,
                note = stringResource(R.string.diag_sweeps_note, snap.lastMs, snap.avgMs, snap.maxMs))
            RuleLine()
            val blockText = blk?.let { DiagLog.maskKeyword(it.keyword) } ?: stringResource(R.string.diag_none)
            Entry(stringResource(R.string.diag_last_block), value = blockText, state = blockText,
                note = blk?.let { stringResource(R.string.diag_last_block_note, pageName(it.page), agoText(now - it.at)) })
        }
        BigButton(stringResource(R.string.diag_export)) {
            val at = System.currentTimeMillis()
            val name = DiagLog.fileName(at)
            val from = if (snapshotOverride != null) snap else DiagStats.snapshot(at)
            failed = !(exportOverride?.invoke(name, DiagLog.text(from, env, at)) ?: exportDiagToDownloads(ctx, name, DiagLog.text(from, env, at)))
            saved = if (failed) "" else name
        }
        if (saved.isNotEmpty()) Label(stringResource(R.string.diag_saved, saved), size = HexTokens.BodySp, lines = Int.MAX_VALUE,
            mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (failed) Label(stringResource(R.string.diag_save_failed), size = HexTokens.BodySp, lines = Int.MAX_VALUE,
            mod = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        Column(Modifier.fillMaxWidth()) {
            Label(stringResource(R.string.diag_privacy), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)
        }
    }
}

/** "12 s ago" in the UI language: the exported file is English, the page is not. */
@Composable
private fun agoText(ms: Long): String {
    val s = ms.coerceAtLeast(0L) / 1000
    return when {
        s < 1 -> stringResource(R.string.diag_ago_now)
        s < 60 -> androidx.compose.ui.res.pluralStringResource(R.plurals.diag_ago_s, s.toInt(), s.toInt())
        s < 3600 -> androidx.compose.ui.res.pluralStringResource(R.plurals.diag_ago_min, (s / 60).toInt(), (s / 60).toInt())
        else -> androidx.compose.ui.res.pluralStringResource(R.plurals.diag_ago_h, (s / 3600).toInt(), (s / 3600).toInt())
    }
}

@Composable
private fun pageName(p: DiagPage): String = stringResource(
    when (p) {
        DiagPage.HOME -> R.string.diag_page_home
        DiagPage.SEARCH -> R.string.diag_page_search
        DiagPage.FEED -> R.string.diag_page_feed
        DiagPage.WATCH -> R.string.diag_page_watch
        DiagPage.SHORTS -> R.string.diag_page_shorts
        DiagPage.CHANNEL -> R.string.diag_page_channel
        DiagPage.PLAYLIST -> R.string.diag_page_playlist
        DiagPage.OTHER -> R.string.diag_page_other
    })

/** Version, language and Android level for the log header: read once per open, never per frame. */
internal fun diagEnv(ctx: Context, running: Boolean): DiagLog.Env {
    val info = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()
    val ev = InjectEvidence.tracker.snapshot(System.currentTimeMillis())
    return DiagLog.Env(
        appVersion = info?.versionName ?: "?",
        versionCode = if (info == null) 0 else if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else @Suppress("DEPRECATION") info.versionCode,
        lang = L10n.current(ctx),
        sdk = Build.VERSION.SDK_INT,
        running = running,
        evidencePages = ev.pages,
        evidenceJson = ev.jsons,
        evidenceSkipped = ev.skipped + ev.pageSkipped)
}
