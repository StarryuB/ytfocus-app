package com.ytfocus.app

import androidx.compose.runtime.saveable.rememberSaveable
import android.content.Context
import android.Manifest
import android.content.Intent
import com.ytfocus.app.vpn.YtVpnService
import com.ytfocus.app.vpn.Watchdog
import com.ytfocus.app.vpn.WatchdogRestart
import com.ytfocus.app.vpn.StopAlert
import com.ytfocus.app.vpn.NotifTargets
import com.ytfocus.app.vpn.NotifChannels
import com.ytfocus.app.vpn.rearmDelayMs
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.ytfocus.app.data.Settings
import com.ytfocus.app.vpn.AutoStart
import com.ytfocus.app.vpn.setupStateAfterResume
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ytfocus.app.ui.CertScreen
import com.ytfocus.app.ui.HomeScreen
import com.ytfocus.app.ui.StatusPage
import com.ytfocus.app.ui.BlocksPage
import com.ytfocus.app.ui.KeywordsPage
import com.ytfocus.app.ui.BrowsersPage
import com.ytfocus.app.ui.WhitelistPage
import com.ytfocus.app.ui.TopicsPage
import com.ytfocus.app.ui.TopicEditPage
import com.ytfocus.app.ui.SettingsScreen
import com.ytfocus.app.ui.SetupScreen
import com.ytfocus.app.ui.SetupFlow
import com.ytfocus.app.ui.isSetupDone
import com.ytfocus.app.ui.setupDoneFast
import com.ytfocus.app.ui.YTFocusTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L10n.wrap(newBase))
    }

    private val navFromNotif = mutableStateOf<String?>(null)

    /* A tap on one of our notifications while the app runs: open the screen it names (whitelisted); no extra means nothing changes. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeStartExtra(intent)
        val extra = NotifTargets.safeExtra { intent.getStringExtra(NotifTargets.EXTRA_SCREEN) } ?: return
        val fast = setupDoneFast(this)
        if (fast != null) navFromNotif.value = NotifTargets.screenFor(extra, fast)
        else lifecycleScope.launch { navFromNotif.value = NotifTargets.screenFor(extra, withContext(Dispatchers.IO) { isSetupDone(this@MainActivity) }) }   /* the CA scan is not run on Main */
    }

    /* A tap on a "turn it back on" alert: ask Home for the big button's start path, once. The extra is removed so a rotation or a second delivery does not start again. */
    private fun takeStartExtra(intent: Intent) {
        val a = NotifTargets.safeExtra { intent.getStringExtra(NotifTargets.EXTRA_ACTION) }
        runCatching { intent.removeExtra(NotifTargets.EXTRA_ACTION) }
        if (a == null) return
        val fast = setupDoneFast(this)
        if (fast != null) { if (NotifTargets.launchAction(a, fast, YtVpnService.isRunning.value)) NotifTargets.startRequested.value = true }
        else lifecycleScope.launch {
            val done = withContext(Dispatchers.IO) { isSetupDone(this@MainActivity) }   /* the CA scan is not run on Main */
            if (NotifTargets.launchAction(a, done, YtVpnService.isRunning.value)) NotifTargets.startRequested.value = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        /* Android 15+ forces edge to edge for targetSdk 35+, so the app draws under the system bars and the keyboard and applies
           the insets itself; PageScaffold is the one place that applies them (WindowInsets.safeDrawing). Opting in on every version
           keeps one mechanism instead of two. RC12 and RC13 (2026-12-10, four scenes) measured the same box bounds before and after
           the box cap; why the cap did not move the box is inferred from this code path, not measured. */
        if (savedInstanceState == null) takeStartExtra(intent)
        NotifChannels.migrate(applicationContext)
        com.ytfocus.app.Dbg.init(applicationContext)
        com.ytfocus.app.inject.Filters.init(applicationContext)
        com.ytfocus.app.inject.Filters.refresh(force = true)
        /* isSetupDone() falls back to isCaInstalled() (CA file load plus a scan of every system CA) when the filter ran but the wizard flag is not set:
           that is read on IO and the first frame waits for it; the cheap cases answer at once */
        val setupFast = setupDoneFast(this)
        val setupState = mutableStateOf<Boolean?>(setupFast)
        if (setupFast == null) lifecycleScope.launch { setupState.value = withContext(Dispatchers.IO) { isSetupDone(this@MainActivity) } }
        /* The wizard marks setup done inside this same session (SetupScreen -> markSetupDone). The read above would keep
           saying "not set up" for the rest of the session, so the auto-start branch could not run until the next app open:
           that is the first-open hole the rig measured (tun0 down at 15 s on the first open, up in 1.7 s from the second).
           Re-read the cheap flag on every resume until it is true. */
        lifecycle.addObserver(androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev != androidx.lifecycle.Lifecycle.Event.ON_RESUME || setupState.value == true) return@LifecycleEventObserver
            val fast = setupDoneFast(this)
            if (fast != null) setupState.value = setupStateAfterResume(setupState.value, fast)
            else lifecycleScope.launch {
                setupState.value = setupStateAfterResume(setupState.value, withContext(Dispatchers.IO) { isSetupDone(this@MainActivity) })
            }
        })
        /* Android 13+: without this the filter's notifications (running notice and
           the "filter stopped" alert) are silently hidden. */
        val askNotif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
        /* An OEM swipe or "clean up" force-stops the app: the system drops the watchdog alarm and nothing
           restarts the filter. Opening the app is the first chance to re-arm it. */
        rearmDelayMs(Watchdog.isArmed(this), YtVpnService.isRunning.value)?.let { delay ->
            WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(this) }, Watchdog.noAlarmFlag(this),
                Watchdog.schedule(this, delay)) { StopAlert.clearNoAlarm(this) }
        }
        setContent {
            YTFocusTheme {
                val setupDone = setupState.value ?: return@YTFocusTheme
                /* the filter was on when the app last ran and it is not up now: bring it back without a tap.
                   Force-stop is the one case Android refuses to undo by itself, so opening the app is the first chance;
                   a missing VPN consent is not fought here, Home's button then asks the system. */
                androidx.compose.runtime.LaunchedEffect(setupDone) {
                    val want = withContext(Dispatchers.IO) { Settings.wantOn(this@MainActivity) }
                    if (AutoStart.shouldStart(want, YtVpnService.isRunning.value, setupDone)) {
                        val prep = runCatching { VpnService.prepare(this@MainActivity) }.getOrNull()
                        if (prep == null) runCatching {
                            ContextCompat.startForegroundService(this@MainActivity,
                                Intent(this@MainActivity, YtVpnService::class.java).setAction(YtVpnService.ACTION_START))
                        }
                    }
                }   /* no frame until the scan answered: no wrong first screen */
                androidx.compose.runtime.LaunchedEffect(setupDone) {
                    /* not after the user skipped step 1, and only once per install: the ask used to come back on every open, right after
                       a Not now on the wizard's first screen. A device without a permission controller: the Home note says notifications are off. */
                    if (setupDone && Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                        SetupFlow.shouldAskNotifications(this@MainActivity)) {
                        if (runCatching { askNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }.isSuccess)
                            SetupFlow.markNotifAsked(this@MainActivity)
                    }
                }
                var editing by rememberSaveable { mutableStateOf(-1) }
                var screen by rememberSaveable { mutableStateOf(NotifTargets.screenFor(NotifTargets.safeExtra { intent?.getStringExtra(NotifTargets.EXTRA_SCREEN) }, setupDone)) }
                var certFrom by rememberSaveable { mutableStateOf("home") }
                var topicsFrom by rememberSaveable { mutableStateOf("home") }
                BackHandler(enabled = screen != "home" && screen != "setup") { screen = NavBack.target(screen, certFrom, topicsFrom) }
                androidx.compose.runtime.LaunchedEffect(navFromNotif.value) { navFromNotif.value?.let { certFrom = "home"; screen = it; navFromNotif.value = null } }
                when (screen) {
                    "home" -> HomeScreen(
                        openBlocks = { screen = "blocks" },
                        openKeywords = { screen = "keywords" },
                        openTopics = { topicsFrom = "home"; screen = "topics" },
                        openBrowsers = { screen = "browsers" },
                        openCert = { certFrom = "home"; screen = "cert" },
                        openSettings = { screen = "settings" },
                        openStatus = { screen = "status" },
                        openWhitelist = { screen = "whitelist" }
                    )
                    "setup" -> SetupScreen(finish = { setupState.value = true; screen = "home" })
                    "blocks" -> BlocksPage(back = { screen = "home" })
                    "topics" -> TopicsPage(back = { screen = topicsFrom }, edit = { editing = it; screen = "topic" })
                    "browsers" -> BrowsersPage(back = { screen = "home" })
                    "topic" -> TopicEditPage(index = editing, back = { screen = "topics" })
                    "keywords" -> KeywordsPage(back = { screen = "home" })
                    "whitelist" -> WhitelistPage(back = { screen = "home" })
                    "status" -> StatusPage(back = { screen = "home" }, openCert = { certFrom = "status"; screen = "cert" })
                    "cert" -> CertScreen(back = { screen = NavBack.target("cert", certFrom) })
                    "settings" -> SettingsScreen(
                        back = { screen = "home" },
                        openTopics = { topicsFrom = "settings"; screen = "topics" },
                        pick = { lang ->
                            L10n.set(this, lang)
                            /* If the filter is running, retitle its notification in the
                               new language; the service itself no-ops when it is not. */
                            runCatching {
                                startService(Intent(this, YtVpnService::class.java).setAction(YtVpnService.ACTION_REFRESH_NOTIF))
                            }.onFailure { com.ytfocus.app.proxy.SwallowLog.w("refreshNotif", it) }
                            recreate()
                        }
                    )
                }
            }
        }
    }
}
