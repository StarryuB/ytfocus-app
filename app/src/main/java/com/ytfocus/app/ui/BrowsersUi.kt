package com.ytfocus.app.ui

import android.content.Intent
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ytfocus.app.R
import com.ytfocus.app.vpn.BrowserFamily
import com.ytfocus.app.vpn.BrowserPrefs
import com.ytfocus.app.vpn.BrowserSelection
import com.ytfocus.app.vpn.Browsers
import com.ytfocus.app.vpn.YtVpnService

/**
 * Which installed browsers the filter covers: one switch per browser that is really installed here.
 * A browser that is not installed has no row (the filter would cover nothing); the last switch cannot be turned off.
 * Every change is saved at once and the running filter is asked to rebuild its allowed list.
 */
@Composable
fun BrowsersPage(back: () -> Unit) {
    val ctx = LocalContext.current
    /* read once per visit: a browser installed while the page is open shows the next time the page opens */
    val installed = remember(ctx) { Browsers.installed(ctx.packageManager) }
    var chosen by remember(ctx) { mutableStateOf(BrowserSelection.effective(BrowserPrefs.get(ctx), installed).toSet()) }
    PageScaffold(stringResource(R.string.browsers_title), back) {
        if (installed.isEmpty()) {
            Card { Entry(stringResource(R.string.browsers_none), value = "", action = null) }
            return@PageScaffold
        }
        Section(stringResource(R.string.browsers_section)) {
            Card {
                installed.forEachIndexed { i, pkg ->
                    if (i > 0) RuleLine()
                    val on = pkg in chosen
                    Toggle(
                        title = Browsers.byPkg(pkg)?.label ?: pkg,
                        note = null,
                        on = on,
                        /* a browser that is off can always be turned on; the last one that is on stays on (off would leave
                           the filter covering nothing) */
                        enabled = BrowserSelection.rowEnabled(chosen, installed, pkg),
                        disabledReason = stringResource(R.string.browsers_last_one),
                        change = {
                            val next = BrowserSelection.toggle(chosen, installed, pkg, it)
                            chosen = next
                            BrowserPrefs.set(ctx, next)
                            /* the tun that is up was built for the old list: same debounce and rate limit as a browser
                               installed or removed (the service rebuilds through the watchdog) */
                            runCatching { ctx.startService(Intent(ctx, YtVpnService::class.java).setAction(YtVpnService.ACTION_BROWSERS_CHANGED)) }
                        })
                }
            }
        }
        /* Firefox keeps its own certificate store: say so on the page that turns it on, not only in the README */
        if (installed.any { it in chosen && Browsers.byPkg(it)?.family == BrowserFamily.GECKO })
            Label(stringResource(R.string.browsers_firefox_note), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE, mod = Modifier.padding(horizontal = 16.dp))
    }
}
