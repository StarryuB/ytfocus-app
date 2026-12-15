package com.ytfocus.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import com.ytfocus.app.L10n
import com.ytfocus.app.MainActivity
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.proxy.ProxyServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

class YtVpnService : VpnService() {

    companion object {
        private const val TAG = "YTFocus"
        private const val PROXY_PORT = 8964
        internal const val MAX_UDP_FLOWS = 64
        internal const val DNS_THREADS = 8
        internal const val DNS_QUEUE = 32
        internal const val UDP_IDLE_MS = 30_000L   /* internal: the timeout scan test reads it */
        /** How often the run checks its own invariants (HealthProbe). Once a minute: cheap next to a running tunnel, and far below the 5 minute watchdog tick that only sees a dead process. */
        internal const val HEALTH_CHECK_MS = 60_000L
        private const val CHANNEL_ID = "ytfocus_vpn"
        private const val ALERT_CHANNEL_ID = NotifChannels.ALERTS
        private const val INFO_CHANNEL_ID = NotifChannels.INFO
        internal const val ACTION_STOP = "com.ytfocus.app.STOP"
        /** Explicit action of a start the user asked for (Home, Setup). A null action is the system's (Always-on, sticky restart). */
        internal const val ACTION_START = "com.ytfocus.app.START"
        /** Boolean extra on the start intent the watchdog sends (only those count toward CaFailPolicy and are dropped after a Stop). */
        internal const val EXTRA_FROM_WATCHDOG = "com.ytfocus.app.FROM_WATCHDOG"
        /** Boolean extra on the start intent of BootReceiver and ReplaceReceiver: a failed start is retried by the watchdog (no alarm is pending yet; an Always-on start is retried the same way, see StartFailPolicy.retryDelayMs). */
        internal const val EXTRA_FROM_BOOT = "com.ytfocus.app.FROM_BOOT"
        internal const val ACTION_REFRESH_NOTIF = "com.ytfocus.app.REFRESH_NOTIF"
        /** The user flipped a row in the browser picker: the running tun was built for the old list and is rebuilt through the watchdog. */
        internal const val ACTION_BROWSERS_CHANGED = "com.ytfocus.app.BROWSERS_CHANGED"
        /* Browsers the filter applies to. Every browser that passes
           isUsableBrowser() is added to the VPN's allowed list; apps not in
           the list bypass the VPN entirely. */
        private val UPSTREAM_DNS = listOf("8.8.8.8", "1.1.1.1")
        val isRunning = MutableStateFlow(false)
        /** True only while the tun loop is reading: isRunning flips before the loop starts, so Home must not say "on"
            from it alone (rig 2026-12-10: tun0 DOWN at 3/8/15 s while Home showed "the filter is on"). */
        val tunUp = MutableStateFlow(false)
        val lastError = MutableStateFlow<Int?>(null)  /* an R.string id, never a string: Home resolves it in the current language */
        /* shared like isRunning: the late steps of a tearDown thread that outlives its instance must see a newer instance's start (a per-instance counter let an old recover thread set isRunning false over a new run) */
        private val startGen = java.util.concurrent.atomic.AtomicInteger()
        @Volatile private var lastRebuildAt: Long? = null
    }

    @Volatile private var vpnInterface: ParcelFileDescriptor? = null
    @Volatile private var proxy: ProxyServer? = null
    @Volatile private var proxyThread: Thread? = null
    @Volatile private var tunThread: Thread? = null
    @Volatile private var tunRunning = false
    @Volatile private var stopRequested = false
    /** the newest start id onStartCommand has seen: a tearDown without a Stop intent stops by it, so a start queued meanwhile survives (StopTarget) */
    @Volatile private var lastStartId = 0
    /** The proxy thread of the current run ended without being stopped (checked right after establish()). */
    @Volatile private var proxyDied = false
    /** The default network as the callback last saw it (Network.networkHandle); null when none. */
    @Volatile private var curNet: Long? = null
    @Volatile private var tcpBridgeRef: TcpBridge? = null
    /** The run's invariant check: a dead fd or proxy inside a live process is invisible to the watchdog. */
    @Volatile private var healthExec: java.util.concurrent.ScheduledExecutorService? = null
    /** When the check first saw isRunning without tunUp (null while they agree): a start sets the flag before the
     *  tun thread flips its own, and that window is not a fault (HealthProbe.MISMATCH_GRACE_MS). */
    @Volatile private var healthMismatchSince: Long? = null

    private fun applyNet(p: NetPlan) {
        /* one failing reset must not skip the others, and nothing may reach the ConnectivityManager callback thread */
        if (p.dropOrigins) Uncaught.guard("applyNet.origins") { proxy?.dropOrigins() }
        if (p.resetDns) Uncaught.guard("applyNet.dns") { dnsUpstream.reset() }
        if (p.closeUdp) Uncaught.guard("applyNet.udp") { udpNat?.closeAll() }
        if (p.resetTcp) Uncaught.guard("applyNet.tcp") { tcpBridgeRef?.resetFlows() }
        if (p.resetProxyLive) Uncaught.guard("applyNet.live") { proxy?.resetLive() }
    }
    private val epoch = RunEpoch()
    private val tearDownGate = TearDownGate()
    /** +1 for every start that opens a run; a tearDown that began before it must not finish over it (StartRace.tearDownMayFinish). */
    @Volatile private var dnsPool = newDnsPool()

    private fun newDnsPool() = boundedDnsPool(DNS_THREADS, DNS_QUEUE)

    private val dnsUpstream = DnsUpstream(UPSTREAM_DNS, systemServers = { systemDnsServers() })
    private val ytIps = YtIpSet()
    private val udpPool = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r, "ytf-udp").apply { isDaemon = true } }
    @Volatile private var udpNat: UdpNat<UdpFlow>? = null
    private var configJob: kotlinx.coroutines.CoroutineScope? = null
    @Volatile private var netCallback: android.net.ConnectivityManager.NetworkCallback? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(L10n.wrap(newBase))
    }

    override fun onCreate() {
        super.onCreate()
        NotifChannels.migrate(this)
        com.ytfocus.app.Dbg.init(applicationContext)
        /* load the filter list (bundled + signed cache) in the VPN process itself: it may run without MainActivity */
        runCatching { com.ytfocus.app.inject.Filters.init(applicationContext) }.onFailure { Log.e(TAG, "filter list init failed; the bundled floor applies", it) }
        runCatching { com.ytfocus.app.inject.Filters.refresh() }.onFailure { Log.e(TAG, "filter list refresh failed", it) }
        /* load saved filter config before the first page is served; unreadable settings must not crash the service before startForeground */
        /* the log names only the exception class: a parse error message can echo the saved text (keywords, topics, channels) */
        runCatching { runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_000L) { Settings.configFlowStrict(this@YtVpnService).first() }?.let { FilterConfig.update(it) } } }   /* STRICT: a failed read must not put defaults over the last good Config (a restart inside a surviving process). main thread: a read that never answers must not hold it (the live follower below applies the settings when they come) */
            .onFailure { Log.e(TAG, "saved settings unreadable (" + it.javaClass.simpleName + "); the config in use stays, the follower below retries") }
        /* keep it live: edits on any settings page apply at once, not only when Home is on screen */
        configJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob()).also { sc ->
            com.ytfocus.app.data.SettingsStore.followConfig(sc, Settings.configFlowStrict(this@YtVpnService))
        }
        /* no proxy build here (ensureProxy): onCreate runs BEFORE onStartCommand's startForeground, and the CA load (first run: RSA-2048 key generation) must come after it; onStartCommand builds the proxy on every path that needs one */
    }

    /** The run's invariants, checked once a minute: a dead tun fd or proxy thread inside a live process is the one
     *  failure neither the watchdog (an alarm in the system, so it only sees a dead process) nor a thread's own
     *  recovery (it fires when the thread ends) can see. Traffic is not part of the check: an idle phone sends no
     *  packet for minutes and that is healthy. */
    private fun startHealthCheck(ep: Int) {
        stopHealthCheck()
        healthMismatchSince = null
        val ex = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ytf-health").apply { isDaemon = true } }
        healthExec = ex
        runCatching {
            ex.scheduleWithFixedDelay({
                Uncaught.guard("health check") {
                    if (stopRequested || !isRunning.value || !epoch.isCurrent(ep)) return@guard
                    val now = android.os.SystemClock.elapsedRealtime()
                    val up = tunUp.value
                    if (up) healthMismatchSince = null else if (healthMismatchSince == null) healthMismatchSince = now
                    val verdict = HealthProbe.verdict(
                        running = isRunning.value, tunUp = up,
                        fdValid = vpnInterface?.fileDescriptor?.valid() == true,
                        proxyAlive = proxyThread?.isAlive == true, proxyStopped = proxy?.isStopped ?: true,
                        mismatchSinceMs = healthMismatchSince, nowMs = now)
                    if (verdict == HealthProbe.Verdict.REBUILD) { Log.w(TAG, "health check: the tunnel or the proxy is gone"); life("health: rebuild"); recoverAfterCrash("health", ep) }
                }
            }, HEALTH_CHECK_MS, HEALTH_CHECK_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
        }.onFailure { Log.w(TAG, "health check could not be scheduled", it) }
    }

    private fun stopHealthCheck() { runCatching { healthExec?.shutdownNow() }; healthExec = null }

    /** The tun was built for the other IP family. Called by the poll and the start path with a tun running; the one rebuild path is checkLinkChange (debounced, at most one a minute, only while the watchdog is armed, because only then does the filter start again). */
    private fun checkRebuild() {
        if (stopRequested || !tunRunning) return
        checkLinkChange()
    }

    /** The default-network callback could not be registered: without it no link change would ever rebuild the tun, so look at the link every NetPollPolicy.POLL_MS. */
    private fun startNetPoll() {
        val ep = epoch.current()
        /* the callback is not registered, so nobody else writes curNet: start from the network that is up now, or a switch inside the first step would look like a first report */
        curNet = runCatching { (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).activeNetwork?.networkHandle }.getOrNull()
        thread(name = "ytfocus-netpoll", isDaemon = true) {
            try {
                while (true) {
                    Thread.sleep(NetPollPolicy.POLL_MS)
                    if (!epoch.isCurrent(ep) || !tunRunning) break
                    val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                    /* what the callback does on a switch or a loss: sockets of the old network are reset now, not after an idle limit of 5 to 30 minutes */
                    val handle = cm.activeNetwork?.networkHandle
                    if (handle != curNet) { val prev = curNet; curNet = handle; applyNet(NetChange.plan(prev, handle)) }
                    val lp = cm.getLinkProperties(cm.activeNetwork) ?: continue
                    latestLinkV4 = linkHasV4(lp)
                    checkRebuild()
                }
            } catch (_: InterruptedException) {
            } catch (e: Exception) { Log.w(TAG, "network poll stopped", e)
            } catch (_: OutOfMemoryError) { Log.w(TAG, "network poll stopped: out of memory") }
        }
    }

    /** A failed start under lockdown: the existing lockdown alert (tap opens the VPN settings). Call after any disarm, which clears it. */
    /** Set per start: a sticky restart or an Always-on start with the watchdog armed gets a retry from failStart (retryDelayMs, like a boot start), so no "leave lockdown" alert at once. A tick left over from an earlier run is not relied on: an app force-stop clears the alarm and the armed flag stays true. */
    @Volatile private var startedBySystem = false
    private fun lockdownStartAlert(fromWatchdog: Boolean, fromBoot: Boolean) {
        runCatching { if (StartFailPolicy.lockdownAlert(AlwaysOn.status(this, packageName).lockdown, fromWatchdog, Watchdog.isArmed(this), fromBoot, startedBySystem)) WatchdogRestart.lockdownStuck({ StopAlert.showLockdownStuck(this) }, Watchdog.lockdownFlag(this), force = true) }
    }

    /** The one way out of a start that did not finish. Not [stale]: schedule the retry a boot/update start needs (after any disarm, so a disarm cancels it), then tear down. [stale]: a tearDown on another thread already ended this run, close what this start opened; a Stop the user asked for is no lockdown failure. Both: the lockdown alert unless a retry is coming. */
    /** Debug-only ordered trail of lifecycle points (no UI text): Dbg writes nothing in a release build. */
    private fun life(m: String) = com.ytfocus.app.Dbg.i(TAG, "life: $m")

    private fun failStart(fromWatchdog: Boolean, fromBoot: Boolean, stale: Boolean = false, noBrowser: Boolean = false) {
        life("start failed stale=$stale watchdog=$fromWatchdog boot=$fromBoot")
        if (stale) {
            abortStaleStart()
            runCatching {
                StartFailPolicy.staleRetryDelayMs(Watchdog.isArmed(this), fromWatchdog, fromBoot, stopRequested, startedBySystem)?.let { d ->
                    WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(this) }, Watchdog.noAlarmFlag(this), Watchdog.schedule(this, d)) { StopAlert.clearNoAlarm(this) }
                }
                /* a Stop that came in meanwhile disarmed and cancelled; the schedule above must not outlive it */
                if (stopRequested) Watchdog.disarm(this)
            }
            if (!stopRequested) lockdownStartAlert(fromWatchdog, fromBoot)
            return
        }
        /* a no-browser start that nothing will retry (the watchdog was disarmed just before): say so, the Home error line is gone with the process */
        if (noBrowser && !stopRequested && !Watchdog.isArmed(this)) runCatching { StopAlert.showBrowserMissing(this) }
        runCatching {
            StartFailPolicy.retryDelayMs(Watchdog.isArmed(this), fromWatchdog, fromBoot, noBrowser, stopRequested, startedBySystem)?.let { d ->
                WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(this) }, Watchdog.noAlarmFlag(this), Watchdog.schedule(this, d)) { StopAlert.clearNoAlarm(this) }
            }
            /* a Stop that came in while this start was failing disarmed and cancelled; the schedule above must not outlive it */
            if (stopRequested) Watchdog.disarm(this)
        }
        lockdownStartAlert(fromWatchdog, fromBoot)
        tearDown()
    }

    /** False when the CA cannot be loaded (see StartGate.caUsable). */
    private fun ensureProxy(): Boolean {
        /* a proxy that tearDown stopped may still have a live thread for a moment: a fast Stop then Start needs a new one */
        if (StartGate.proxyReusable(proxyThread?.isAlive == true, proxy?.isStopped ?: true)) return true
        val ep = epoch.current()
        var created: ProxyServer? = null
        if (!StartGate.caUsable { created = ProxyServer(this, PROXY_PORT) }) { Log.e(TAG, "CA could not be loaded"); return false }
        proxy = created
        proxyDied = false
        val px = created
        proxyThread = thread(name = "ytfocus-proxy") {
            try {
                px?.startBlocking()
                if (RecoverGate.proxyExitIsCrash(threw = false, stoppedByUs = px?.isStopped ?: true)) {
                    Log.e(TAG, "proxy returned without being stopped")
                    if (epoch.isCurrent(ep)) proxyDied = true
                    recoverAfterCrash("proxy", ep)
                }
            }
            catch (e: Throwable) { Log.e(TAG, "proxy thread died: " + e.javaClass.simpleName)
                if (epoch.isCurrent(ep)) proxyDied = true
                recoverAfterCrash("proxy", ep)
            }
        }
        return true
    }

    /* A dead tun or proxy thread leaves the VPN up but the browser blackholed.
       Tear down truthfully (isRunning=false) and alert; the still-armed
       watchdog restarts the service within a minute. */
    private fun recoverAfterCrash(what: String, ep: Int) {
        /* a crash report from an older run (fast Stop then Start) must not kill the new run */
        if (stopRequested || !RecoverGate.tunnelUp(vpnInterface != null, tunRunning) || !epoch.isCurrent(ep)) return
        Log.e(TAG, "$what thread died unexpectedly; tearing down for watchdog restart")
        thread(name = "ytfocus-recover") {
          try {
            if (!epoch.isCurrent(ep)) return@thread
            /* the running-state tick is 5 min away: restart in seconds. Read before notifyStoppedIfUnexpected, which sets stopRequested. */
            CrashRestart.delayMs(Watchdog.isArmed(this), isRunning.value, stopRequested, Watchdog.downCount(this), runCatching { AlwaysOn.status(this, packageName).lockdown }.getOrDefault(false))?.let { Watchdog.schedule(this, it); if (stopRequested) Watchdog.disarm(this) }
            notifyStoppedIfUnexpected(ep = ep)
            if (!epoch.isCurrent(ep)) return@thread   /* a Stop + Start moved the run on while we posted: tearing down now would kill the new run */
            tearDown(onlyRun = ep)
          } catch (e: Throwable) {
            com.ytfocus.app.proxy.SwallowLog.w("recover thread", e)
            try { Watchdog.schedule(this, RebuildGate.RESTART_MS) } catch (_: Throwable) {}   /* the still-armed watchdog starts the filter again */
          }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        if (android.os.Build.VERSION.SDK_INT >= 29) runCatching { AlwaysOn.record(this, isAlwaysOn, isLockdownEnabled) }
        if (StartPolicy.kind(intent?.action) == StartPolicy.Kind.STOP) {
            Log.i(TAG, "stop requested via intent")
            life("stop intent")
            stopRequested = true
            Watchdog.disarm(this)
            tearDown(stopStartId = startId)
            /* tearDown did nothing when its gate was already closed (second Stop, Stop after onRevoke or a crash teardown): end this start ourselves, by id */
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_BROWSERS_CHANGED) {
            /* The picker saved a new set. A running tun keeps the old allowed list until it is rebuilt; the gate below
               debounces and rate-limits that, and the still-armed watchdog brings the filter back (same path as a
               browser installed or removed while the filter runs). Nothing runs: nothing to rebuild. */
            if (vpnInterface != null) { life("browsers changed"); checkBrowserChange(); return START_STICKY }
            life("browsers changed, no tun")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (StartPolicy.kind(intent?.action) == StartPolicy.Kind.REFRESH) {
            /* Language changed while the filter runs: rebuild the foreground
               notification. attachBaseContext froze the locale at creation, so
               plain getString would stay in the old language. */
            if (vpnInterface != null) {
                val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
                runCatching { nm.notify(1, buildRunningNotification(nm)) }   /* a throw in onStartCommand ends the process */
                life("refresh notif")
                return START_STICKY
            }
            life("refresh ignored, no tun")
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val fromWatchdog = intent?.getBooleanExtra(EXTRA_FROM_WATCHDOG, false) == true
        val fromBoot = intent?.getBooleanExtra(EXTRA_FROM_BOOT, false) == true
        startedBySystem = StartPolicy.isSystemStart(intent?.action)
        if (vpnInterface == null && !(StartGate.watchdogStartAllowed(fromWatchdog, Watchdog.isArmed(this)) && StartGate.stickyStartAllowed(intent != null, Watchdog.isArmed(this)))) {
            /* the user's Stop disarmed the watchdog after its alarm had fired: do not restart. The system still expects startForeground for this start, so satisfy it, then stop. */
            Log.w(TAG, "watchdog start after Stop ignored")
            life("start: watchdog start after Stop ignored")
            runCatching { startForegroundCompat(buildRunningNotification(getSystemService(NOTIFICATION_SERVICE) as NotificationManager)) }
            tearDown(stopStartId = startId)
            /* the Stop that disarmed the watchdog already ran tearDown, whose gate is closed: it did nothing here. End this start ourselves (by id: a newer Start survives). */
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
            return START_NOT_STICKY
        }
        stopRequested = false
        if (StartGate.step(vpnInterface != null) == StartGate.Step.NOTHING) { life("start: second start intent, nothing to open"); return START_STICKY }   /* a second start intent in a running run: nothing to open */
        tearDownGate.rearm()   /* a new run: its tearDown may run once */
        lastError.value = null   /* a new attempt: an error from an earlier one must not show (Setup VPN step) before this one fails or works */
        startGen.incrementAndGet()
        val startEp = epoch.current()   /* a tearDown on another thread moves it: this start is then stale */

        /* A fast Stop->Start can reach this same instance before onDestroy:
           proxy and dnsPool were shut down by tearDown, so rebuild them. */
        /* always a new pool: an old tun loop still winding down holds the old one (captured on entry) and shuts only that */
        val oldPool = dnsPool; dnsPool = newDnsPool(); runCatching { oldPool.shutdown() }

        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (!startForegroundCompat(buildRunningNotification(nm))) {
            lastError.value = R.string.vpn_failed
            /* the watchdog's restart was refused at startForeground: its start call did not throw, so tell the user here (once per episode) */
            life("start: startForeground refused")
            if (StartFailPolicy.fgsRefusedAlert(Watchdog.isArmed(this), startedBySystem)) WatchdogRestart.fgsRefused({ StopAlert.show(this) }, Watchdog.alertFlag(this))
            failStart(fromWatchdog, fromBoot)
            return START_NOT_STICKY
        }
        /* the user's own Start is accepted: the old "stopped" (id 2) and "permission reset" (id 3) alerts are stale now, not after the CA load, proxy bind and establish below */
        life("start: accept, clear alerts if user start watchdog=$fromWatchdog boot=$fromBoot")
        if (StartPolicy.clearsStaleAlertsOnAccept(fromWatchdog, fromBoot)) StopAlert.clear(this)
        /* only now: the system gives startForegroundService about 10 s, CA load and proxy bind come after it */
        val proxyOk = ensureProxy()
        if (!proxyOk) {
            /* no CA, no filter: say so on Home instead of crashing. START_NOT_STICKY: the system does not restart the service, the user presses Start. The watchdog is armed only after a successful start, so it retries (with back-off) only if an earlier run armed it; a first start that never succeeded is not retried. After CaFailPolicy.MAX_RETRIES failures in a row it disarms and alerts once. */
            lastError.value = R.string.ca_failed
            life("start: CA unreadable")
            /* 6 retries (watchdog back-off), then give up: disarm and tell the user once. Home keeps showing ca_failed. */
            val n = if (fromWatchdog) Watchdog.bumpCaFail(this) else 0   /* a user pressing Start does not count against the watchdog */
            val d = CaFailPolicy.onFailure(n, fromWatchdog)
            if (d.disarm) Watchdog.disarm(this)
            if (d.alert) WatchdogRestart.caFailedAlert({ StopAlert.showCaFailed(this) }, Watchdog.caAlertFlag(this))
            /* system start (always-on, null intent): no screen is open, a CA that cannot be read needs a notification now. A watchdog start is covered above (alert after the retry limit), so it is not alerted twice. */
            if (StartPolicy.alertOnCaFailure(StartPolicy.isSystemStart(intent?.action), fromWatchdog || fromBoot)) notifyCaFailed()
            failStart(fromWatchdog, fromBoot)
            return START_NOT_STICKY
        }

        val builder = Builder()
            .setSession("YTFocus")
            /* the tun fd is non-blocking by default; the read loop then woke 200x/s while idle */
            .setBlocking(true)
            .addDnsServer("8.8.8.8")
            /* no setHttpProxy: browser traffic is steered by TcpBridge (by SNI) so the
               proxy port is only used, with a token, by this app */

        val dualStack = underlyingHasV4()
        establishedDualStack = dualStack
        latestLinkV4 = dualStack
        Log.i(TAG, "underlying network has IPv4: $dualStack (IPv6 sink " + (if (dualStack) "on" else "off") + ")")
        for ((a, pfx) in VpnPlan.addresses(dualStack)) builder.addAddress(a, pfx)
        for ((a, pfx) in VpnPlan.routes(dualStack)) builder.addRoute(a, pfx)

        /* The user's picker choice, cut down to the browsers whose APK is really here. BrowserSelection.effective never
           returns an empty list while a browser is installed, so a stale or empty choice cannot leave the tun covering
           nothing. A package can still disappear between the check and addAllowedApplication: skip it, do not fail. */
        var browserFound = false
        val covered = usableBrowsers()
        for (pkg in covered) {
            try {
                builder.addAllowedApplication(pkg)
                browserFound = true
                com.ytfocus.app.Dbg.i(TAG, "filtering browser: $pkg")
            } catch (_: PackageManager.NameNotFoundException) { com.ytfocus.app.Dbg.i(TAG, "browser vanished before establish: $pkg") }
        }
        establishedBrowsers = covered   /* what this tun was built for: the package watch and the picker compare against it */
        if (!StartGate.mayEstablish(browserFound)) {
            Log.w(TAG, "no supported browser installed; not starting (the VPN would cover every app)")
            life("start: no browser")
            lastError.value = R.string.browser_missing
            val noBrowserN = if (fromWatchdog || fromBoot || startedBySystem) Watchdog.bumpNoBrowser(this) else 0
            if (StartGate.disarmsOnMissingBrowser(fromWatchdog, noBrowserN, fromBoot, startedBySystem)) Watchdog.disarm(this)
            failStart(fromWatchdog, fromBoot, noBrowser = true)
            return START_NOT_STICKY
        }

        /* After a reboot or process death the system forgets which app is the
           "prepared" VPN; prepare() returns null when the user already consented
           and re-binds that state, so establish() works without a screen. */
        try {
            if (VpnService.prepare(this) != null) {
                Log.w(TAG, "vpn consent missing, user must open the app")
                life("start: consent missing")
                notifyConsentMissing()
                if (StartGate.disarmsWatchdogForConsent(consentMissing = true)) Watchdog.disarm(this, keepWantsOn = true)
                /* No retry brings a consent back without a screen, but the system can hand it back on its own (the user
                   allows it again in Settings, or an Always-on start). Ask again on the probe cadence: it reads the app-op
                   first and only starts the service when a start can work, so a blocked consent costs no start. Scheduled
                   before failStart: the retry it would add needs an armed watchdog, and this start just disarmed it. */
                WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(this) }, Watchdog.noAlarmFlag(this), Watchdog.schedule(this, ConsentGate.PROBE_MS, preferExact = false)) { StopAlert.clearNoAlarm(this) }
                lastError.value = R.string.vpn_denied
                failStart(fromWatchdog, fromBoot)
                return START_NOT_STICKY
            }
        } catch (e: Exception) { Log.w(TAG, "prepare failed", e) }
        try {
            vpnInterface = builder.establish()
        } catch (e: Exception) {
            Log.e(TAG, "establish failed", e)
            vpnInterface = null
        }
        if (vpnInterface == null) {
            life("start: establish returned null")
            lastError.value = if (browserFound) R.string.vpn_failed else R.string.browser_missing
            failStart(fromWatchdog, fromBoot)
            return START_NOT_STICKY
        }
        if (!StartGate.proxyUsable(proxyThread?.isAlive == true, proxy?.isStopped ?: true, proxyDied)) {
            Log.e(TAG, "proxy is not running; closing the tunnel instead of swallowing traffic")
            life("start: proxy not usable")
            lastError.value = R.string.vpn_failed
            failStart(fromWatchdog, fromBoot)
            return START_NOT_STICKY
        }
        /* a tearDown (recover thread, onRevoke, Stop) ran while this start was opening: it saw no tunnel, so what this start opened is ours to close */
        if (!StartRace.startStillCurrent(epoch.isCurrent(startEp), stopRequested)) { life("start: stale run"); failStart(fromWatchdog, fromBoot, stale = true); return START_NOT_STICKY }
        lastError.value = null
        /* running again: the watchdog's own alert goes (the flag), and StopAlert.clear below removes ids 2 and 3 for every kind of start */
        if (WatchdogRestart.takeShown(Watchdog.alertFlag(this))) StopAlert.clear(this)
        com.ytfocus.app.inject.InjectEvidence.tracker.reset()
        resetRun()
        isRunning.value = true
        com.ytfocus.app.ui.SetupFlow.markVpnRan(this)
        life("start: clear alerts")
        StopAlert.clear(this)   /* the old "filter stopped" (id 2) and "VPN permission reset" (id 3) notices must not stay once the filter runs again */

        /* Wi-Fi <-> cellular or a dropped network kills every pooled TLS
           connection to YouTube; a stale pooled socket would cost one failed
           request + retry per host. Drop the pool as soon as a network goes. */
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val cb = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onLost(network: android.net.Network) {
                    /* the old network reported lost after the new one is up: the new one's flows stay */
                    if (NetChange.isStaleLost(network.networkHandle, curNet)) return
                    val prev = curNet; curNet = null
                    applyNet(NetChange.plan(prev, null))
                }
                /* a new default network (Wi-Fi <-> 4G): pooled sockets, UDP and TCP flows and live proxy sessions belong to the old one */
                override fun onAvailable(network: android.net.Network) {
                    val prev = curNet; curNet = network.networkHandle
                    applyNet(NetChange.plan(prev, curNet))
                }
                /* the network gained or lost IPv4: the tun was built for the other case. Tear down; the armed watchdog starts it again (within a minute) and the builder is rebuilt for the new network. The filter is off meanwhile. */
                override fun onLinkPropertiesChanged(network: android.net.Network, lp: android.net.LinkProperties) {
                    try {
                    latestLinkV4 = linkHasV4(lp)
                    if (!tunRunning) return   /* the first call comes before the tun runs: checked right after establish */
                    checkRebuild()   /* start-fail lane: same job through VpnPlan.needsRebuild; the shared rebuildPending flag makes the second call a no-op */
                    } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("link props", e) }   /* nothing may reach the ConnectivityManager callback thread */
                }
            }
            curNet = null
            cm.registerDefaultNetworkCallback(cb)
            netCallback = cb
        } catch (e: Exception) { Log.e(TAG, "network callback registration failed; polling the link instead", e); startNetPoll() }
        registerPackageWatch()

        if (!StartRace.startStillCurrent(epoch.isCurrent(startEp), stopRequested)) { life("start: stale run"); failStart(fromWatchdog, fromBoot, stale = true); return START_NOT_STICKY }
        tunRunning = true
        latestLinkV4 = underlyingHasV4()
        checkRebuild()   /* the link may have changed since underlyingHasV4(): the callback's first events returned early while tunRunning was false. A no-op until the watchdog is armed: it is called again after Watchdog.arm() below. */
        val pfd = vpnInterface
        val tunEpoch = epoch.current()
        /* a filter is up: the browser-missing alert is stale. A tun built for a network without IPv4 is IPv4-only and YouTube gets no address it can use (fails closed): say so (cleared when the tun is built for a network with IPv4) */
        runCatching { StopAlert.clearBrowserMissing(this); WatchdogRestart.ipv6Notice(establishedDualStack, Watchdog.ipv6Flag(this), { StopAlert.showIpv6Only(this) }, { StopAlert.clearIpv6Only(this) }) }
        tunThread = thread(name = "ytfocus-tun") {
            try {
                tunUp.value = true
                val why = runTunLoop(pfd!!)
                /* the loop ended and nobody asked for it (tun closed or unreadable): without this the thread died quietly with the fd still open, and every packet was black-holed */
                if (TunReader.needsRecovery(why)) { Log.e(TAG, "tun loop ended unexpectedly: $why"); recoverAfterCrash("tun", tunEpoch) }
            }
            catch (e: Exception) {
                /* nothing reads the tun any more: tear down so the watchdog restarts it, as for an Error below */
                Log.e(TAG, "tun thread died: " + e.javaClass.simpleName)
                recoverAfterCrash("tun", tunEpoch)
            }
            catch (e: Throwable) {
                recoverAfterCrash("tun", tunEpoch)
            }
            finally { tunUp.value = false }   /* the loop is gone: the status line must stop claiming the filter is on */
        }
        Log.i(TAG, "vpn established, tun loop started")
        life("start: running")
        startHealthCheck(tunEpoch)
        Watchdog.arm(this, resetDown = ArmPolicy.userStart(intent != null, intent?.action, fromWatchdog))
        /* after arm: shouldTearDownOnLinkChange needs the armed watchdog (the first start is not armed before this). The link may have changed since underlyingHasV4(): the callback's first events returned early while tunRunning was false. */
        checkRebuild()
        return START_STICKY
    }

    /* dataSync is capped at 6 h per 24 h on Android 15+ (onTimeout, then a crash), which would kill
       a VPN that must stay up for days. systemExempted is the documented type for VPN apps; if the
       system refuses it, specialUse has no cap. */
    /* Built fresh through L10n.wrap(this) on every call: attachBaseContext froze
       the locale at service creation, so reading getString straight from the
       service would keep the language the service started in. */
    private fun buildRunningNotification(nm: NotificationManager): Notification {
        val c = L10n.wrap(this)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, c.getString(R.string.notif_channel_running), NotificationManager.IMPORTANCE_LOW).apply { description = c.getString(R.string.notif_channel_running_desc) }
        )
        val openApp = NotifTargets.pending(this, NotifTargets.HOME)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, YtVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(c.getString(R.string.notif_title))
            .setSmallIcon(R.drawable.ic_stat)
            .setVisibility(Notification.VISIBILITY_SECRET)   /* nothing of the running notice on the lock screen */
            .setDeleteIntent(PendingIntent.getService(this, 3, Intent(this, YtVpnService::class.java).setAction(ACTION_REFRESH_NOTIF), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))   /* swiped away on Android 14+: post it again, the Stop button must stay reachable */
            .setContentIntent(openApp)
            .addAction(Notification.Action.Builder(null, c.getString(R.string.stop_vpn), stop).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)   /* re-posts (language change, swipe, restart) stay silent and do not pop again */
        /* API 31+: do not hold the notification back (it has the Stop button); minSdk is 30 */
        if (android.os.Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    /** False when the system refuses every foreground type: the caller must stop with an error, not crash. */
    private fun startForegroundCompat(n: Notification): Boolean {
        if (android.os.Build.VERSION.SDK_INT < 34) {
            return try { startForeground(1, n); true } catch (e: Exception) { Log.e(TAG, "startForeground refused", e); false }
        }
        try {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "systemExempted refused, using specialUse", e)
        }
        return try {
            startForeground(1, n, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); true
        } catch (e: Exception) { Log.e(TAG, "specialUse refused too", e); false }
    }

    /* A package is only a real browser if its APK actually exists on disk;
       some ROMs/emulators keep stub package entries (no APK) for Chrome. */
    private fun isUsableBrowser(pkg: String): Boolean = Browsers.isUsable(packageManager, pkg)

    /* ---------------- tun packet loop ----------------
       The VPN sets no HTTP proxy: every TCP flow of the browser lands on tun0 and
       ends in TcpBridge (steered by SNI). The other packets land on tun0 too and
       must not blackhole:
         - UDP/TCP port 53: DNS relay - forwarded to the upstream resolver
           through a protect()-ed socket and answered back into tun0.
         - UDP to a learned YouTube address: ICMP port-unreachable, so a QUIC
           attempt to YouTube fails fast and the browser falls back to TCP
           instead of waiting out a timeout (UdpPolicy.classify over YtIpSet;
           counted via InjectEvidence.quicDropped). UDP to an address the DNS
           relay learned for a non-YouTube name is forwarded untouched through
           the NAT, so QUIC to other sites keeps its speed; an address never
           seen resolved, or whose entry expired, still gets ICMP.
         - TCP (non-DNS): terminated in userspace by TcpBridge and handed to the local MITM proxy (by SNI). */
    @Volatile private var droppedPackets = 0
    /** Class name only: an exception message can carry an address or a host name. */
    private fun tunPacketFailed(e: Exception) {
        val n = ++droppedPackets
        if (DropLog.shouldLog(n)) Log.w(TAG, "packet dropped after " + e.javaClass.simpleName + " (#" + n + ")")
    }

    private fun runTunLoop(pfd: ParcelFileDescriptor): TunExit {
        val pool = dnsPool   /* this run's pool: a newer run replaces the field, and this loop must never shut that one down */
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val tcpBridge = TcpBridge(this, output, PROXY_PORT) { sni, ip -> ytIps.learnFromSni(sni, ip, System.currentTimeMillis()) }
        tcpBridgeRef = tcpBridge
        tcpBridge.isMitmHost = { h -> com.ytfocus.app.inject.FilterConfig.isTarget(h) }
        tcpBridge.isYtIp = { ip -> ytIps.contains(ip, System.currentTimeMillis()) }
        tcpBridge.isKnownOtherIp = { ip -> ytIps.knownOther(ip, System.currentTimeMillis()) }
        tcpBridge.strictPrivateDns = { PrivateDns.isStrict(this@YtVpnService) }
        tcpBridge.privateDnsHost = { PrivateDns.specifier(this@YtVpnService) }
        /* DNS over TCP (a truncated UDP answer makes the client retry here): filtered and learned exactly like the UDP path */
        tcpBridge.dnsResolver = { q ->
            val a = dnsQueryForTcp(q)
            if (a != null) ytIps.learnFromDns(q, a, System.currentTimeMillis())
            a
        }
        val nat = UdpNat<UdpFlow>(MAX_UDP_FLOWS, UDP_IDLE_MS, { k -> openUdpFlow(k, output) }, { it.close() })
        udpNat = nat
        val icmp = IcmpLimiter()
        val sweeper = java.util.concurrent.Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "ytf-udp-sweep").apply { isDaemon = true } }
        sweeper.scheduleWithFixedDelay({ runCatching { nat.sweep(System.currentTimeMillis()) } }, 5, 5, java.util.concurrent.TimeUnit.SECONDS)
        val buf = ByteArray(32767)
        val reader = TunReader({ input.read(it) }, { tunRunning })
        try {
        while (tunRunning) {
            val nRead = reader.next(buf)
            if (nRead < 0) break
            if (nRead == 0) continue   /* the reader has slept: a non-blocking fd with no data never spins */
            /* IPv6 is routed into the tun only to be refused at once (ICMPv6 unreachable): the browser then uses IPv4, which is filtered */
            if (((buf[0].toInt() shr 4) and 0xF) == 6) {
                val ip6 = PacketGuard.parse6(buf, nRead)
                if (ip6 != null && PacketGuard.icmp6Allowed(buf, ip6.total) && icmp6Limit.tryTake(System.currentTimeMillis())) {
                    try { synchronized(output) { output.write(PacketBuild.buildIcmp6Unreachable(buf, ip6.total, 4)) } } catch (_: Exception) {}
                }
                continue
            }
            /* one packet that throws (an ICMP or local-DNS write to a tun that is closing, a bug in the UDP or TCP code) is dropped: it must not end the loop with the tunnel up and nothing reading it. A dead tun ends the loop through the next read (TunReader). */
            /* malformed, truncated and fragmented packets are dropped here (PacketGuard) */
            try {
            val ipi = PacketGuard.parse(buf, nRead) ?: continue
            val n = ipi.total
            val pkt = buf.copyOf(n)
            val ihl = ipi.ihl
            val proto = ipi.proto
            when (proto) {
                17 -> { // UDP
                    val (pOff, pLen) = PacketGuard.udpPayload(pkt, ipi) ?: continue
                    val srcPort = u16(pkt, ihl)
                    val dstPort = u16(pkt, ihl + 2)
                    lastSrcIp = pkt.copyOfRange(12, 16)
                    val dstInt = ((pkt[16].toInt() and 0xFF) shl 24) or ((pkt[17].toInt() and 0xFF) shl 16) or ((pkt[18].toInt() and 0xFF) shl 8) or (pkt[19].toInt() and 0xFF)
                    val action = UdpPolicy.classify(dstInt, dstPort, ytIps, System.currentTimeMillis())
                    if (action == UdpAction.FORWARD) {
                        /* not YouTube: forward untouched, so QUIC to other sites keeps its speed */
                        val flow = nat.get(UdpNat.Key(srcPort, dstInt, dstPort), System.currentTimeMillis())
                        if (flow != null && pLen <= 1472) flow.send(pkt, pOff, pLen)
                        else if (PacketGuard.icmpAllowed(pkt) && icmp.allow(UdpNat.Key(srcPort, dstInt, dstPort), System.currentTimeMillis())) synchronized(output) { output.write(buildIcmpUnreachable(pkt, ihl, n)) }
                    } else if (dstPort == 53) {
                        val query = pkt.copyOfRange(pOff, pOff + pLen)
                        val srcIp = pkt.copyOfRange(16, 20)
                        val dstIp = pkt.copyOfRange(12, 16)
                        val local = filterDns(query)
                        if (local != null) {
                            synchronized(output) { output.write(buildUdpPacket(srcIp, dstIp, 53, srcPort, local)) }
                        } else {
                            /* resolve off the tun thread: a slow upstream must not stall every other packet */
                            val queued = System.currentTimeMillis()
                            try { pool.execute {
                              try {   /* heap OutOfMemoryError in one query: drop that query, never end the pool thread (an uncaught Error ends the process) */
                                if (!dnsFresh(queued, System.currentTimeMillis())) return@execute   /* the client has given up on it */
                                val raw = dnsQuery(query)
                                if (raw != null) ytIps.learnFromDns(query, raw, System.currentTimeMillis())
                                /* too big for the client or the tun: TC, the client retries over TCP; no answer in time: SERVFAIL now */
                                val reply = (if (raw != null) DnsUtil.fitReply(query, raw) else null) ?: DnsUtil.servfail(query) ?: return@execute
                                try {
                                    synchronized(output) { output.write(buildUdpPacket(srcIp, dstIp, 53, srcPort, reply)) }
                                } catch (_: Exception) {}
                              } catch (_: OutOfMemoryError) { logDnsFail("out of memory") }
                                }
                            } catch (_: java.util.concurrent.RejectedExecutionException) {
                                /* queue full or pool shut down */
                                DnsUtil.servfail(query)?.let { sf -> try { synchronized(output) { output.write(buildUdpPacket(srcIp, dstIp, 53, srcPort, sf)) } } catch (_: Exception) {} }
                            }
                        }
                    } else {
                        if (UdpPolicy.isYoutubeQuic(dstInt, dstPort, ytIps, System.currentTimeMillis())) com.ytfocus.app.inject.InjectEvidence.tracker.quicDropped(dstInt)
                        /* no ICMP error for multicast, broadcast, loopback or a non-unicast source (RFC 1122 3.2.2) */
                        if (PacketGuard.icmpAllowed(pkt) && icmp.allow(UdpNat.Key(srcPort, dstInt, dstPort), System.currentTimeMillis())) synchronized(output) { output.write(buildIcmpUnreachable(pkt, ihl, n)) }
                    }
                }
                6 -> { // TCP: terminate in userspace and hand to the MITM proxy (browser ignored the proxy)
                    tcpBridge.handle(pkt, n, ihl)
                }
                else -> { /* drop */ }
            }
            } catch (e: Exception) { tunPacketFailed(e) }
        }
        /* the cleanup below also runs when the loop throws: the sweeper, the UDP sockets and the TCP flows with their upstream sockets are this run's to close */
        } finally {
            try { sweeper.shutdownNow(); nat.closeAll(); udpNat = RunScoped.clearIfSame(udpNat, nat) } catch (_: Exception) {}
            try { tcpBridge.shutdown() } catch (_: Exception) {}
            tcpBridgeRef = RunScoped.clearIfSame(tcpBridgeRef, tcpBridge)
            pool.shutdownNow()
        }
        Log.i(TAG, "tun loop exited")
        return reader.exit ?: TunExit.STOPPED
    }


    /* ECH defense: answer HTTPS(65)/SVCB(64) queries with NODATA locally so
       browsers cannot discover ECH keys (ECH encrypts the ClientHello SNI the
       proxy needs to pick the per-host cert). One-question queries only. */
    private fun filterDns(query: ByteArray): ByteArray? =
        DnsUtil.nodataFor(query) ?: DnsUtil.nxdomainFor(query) { PrivateDns.specifier(this) }

    /* Own protect()-ed socket per query and a transaction-ID check: a late
       reply to an earlier (timed-out) query can no longer be returned as the
       answer to a different one. */
    @Volatile private var dnsFailCount = 0

    /* The relay is silent by design (hot path); log the first few failures and
       every 100th so a broken upstream is diagnosable from logcat. */
    private fun logDnsFail(msg: String) {
        dnsFailCount++
        if (dnsFailCount <= 5 || dnsFailCount % 100 == 0) com.ytfocus.app.Dbg.w(TAG, "dns relay failed #$dnsFailCount: $msg")
    }

    /** DNS servers of the active non-VPN network; empty when unknown. */
    private fun systemDnsServers(): List<String> = runCatching {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        cm.allNetworks.filter { n ->
            val caps = cm.getNetworkCapabilities(n)
            /* only a network that is not our VPN, reaches the internet and has been validated: not a dead Wi-Fi or a captive portal */
            caps != null && !caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.flatMap { n -> cm.getLinkProperties(n)?.dnsServers.orEmpty() }
            .let { pickSystemDns(it) }
    }.getOrDefault(emptyList())

    private fun dnsQuery(query: ByteArray): ByteArray? =
        dnsUpstream.resolveTimed(query) { server, q, ms -> dnsQueryOne(InetAddress.getByName(server), q, ms) }

    private fun dnsQueryOne(upstream: InetAddress, query: ByteArray, timeoutMs: Int): ByteArray? {
        val socket = try { DatagramSocket() } catch (e: Exception) { return null }
        return try {
            protect(socket)
            socket.send(DatagramPacket(query, query.size, upstream, 53))
            val buf = ByteArray(65535)
            val deadline = System.currentTimeMillis() + timeoutMs
            var out: ByteArray? = null
            while (out == null) {
                val left = (deadline - System.currentTimeMillis()).toInt()
                if (left <= 0) break
                socket.soTimeout = left
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                if (DnsUtil.isReplyTo(query, buf, resp.length)) out = buf.copyOf(resp.length)
            }
            if (out == null) logDnsFail("timeout waiting for upstream")
            out
        } catch (e: Exception) {
            logDnsFail(e.javaClass.simpleName + ": " + e.message)
            null
        } finally { try { socket.close() } catch (_: Exception) {} }
    }

    /** UDP first; when the upstream says TC (answer too big for UDP) ask the same servers over TCP, so a DNS-over-TCP client gets the whole answer. */
    private fun dnsQueryForTcp(query: ByteArray): ByteArray? =
        dnsTcpFallback({ dnsQuery(query) }) { dnsUpstream.resolveTimed(query) { server, q, ms -> dnsQueryOneTcp(InetAddress.getByName(server), q, ms) } }

    /** One DNS query over TCP to [upstream]; the whole exchange (connect, send, both reads) stays inside [timeoutMs], a trickling server cannot stretch it. */
    private fun dnsQueryOneTcp(upstream: InetAddress, query: ByteArray, timeoutMs: Int): ByteArray? {
        val s = java.net.Socket()
        val deadline = System.currentTimeMillis() + timeoutMs
        fun left(): Int = (deadline - System.currentTimeMillis()).toInt()
        return try {
            protect(s)                                   // before connect: the connection must not loop back into the tun
            s.connect(java.net.InetSocketAddress(upstream, 53), maxOf(1, left()))
            s.soTimeout = maxOf(1, left())
            val o = s.getOutputStream(); o.write(DnsUtil.frame(query)); o.flush()
            val inp = s.getInputStream()
            fun readN(n: Int): ByteArray? {
                val b = ByteArray(n); var got = 0
                while (got < n) {
                    val l = left(); if (l <= 0) return null
                    s.soTimeout = l
                    val r = inp.read(b, got, n - got); if (r < 0) return null
                    got += r
                }
                return b
            }
            val h = readN(2) ?: return null
            val n = ((h[0].toInt() and 0xFF) shl 8) or (h[1].toInt() and 0xFF)   // at most 65535 by construction
            if (n < 12) return null
            val b = readN(n) ?: return null
            if (DnsUtil.isReplyTo(query, b)) b else null
        } catch (e: Exception) { logDnsFail("tcp " + e.javaClass.simpleName); null }
        finally { try { s.close() } catch (_: Exception) {} }
    }

    /* One forwarded UDP flow: a protect()-ed socket connected to the server; a reader thread puts replies
       back into tun0 as UDP packets from the server to the client. */
    private inner class UdpFlow(val sock: DatagramSocket, val cIp: ByteArray, val sIp: ByteArray, val cPort: Int, val sPort: Int) {
        fun send(pkt: ByteArray, off: Int, len: Int) { try { sock.send(DatagramPacket(pkt, off, len)) } catch (_: Exception) {} }
        fun close() { try { sock.close() } catch (_: Exception) {} }
    }

    private fun openUdpFlow(k: UdpNat.Key, output: FileOutputStream): UdpFlow? {
        val src = lastSrcIp ?: return null
        val dstB = v4Bytes(k.dstIp)
        return FlowOpen.open(
            { DatagramSocket() },
            { sock -> protect(sock); sock.connect(InetAddress.getByAddress(dstB), k.dstPort); UdpFlow(sock, src, dstB, k.srcPort, k.dstPort) },
            { flow ->
                try { udpPool.execute {
                    val buf = ByteArray(2048)
                    try {
                        while (!flow.sock.isClosed) {
                            val dp = DatagramPacket(buf, buf.size)
                            flow.sock.receive(dp)
                            udpNat?.touch(k, System.currentTimeMillis())   /* replies keep the flow alive */
                            if (dp.length > 1472) continue
                            val payload = buf.copyOf(dp.length)
                            synchronized(output) { output.write(buildUdpPacket(dstB, src, k.dstPort, k.srcPort, payload)) }
                        }
                    } catch (_: Exception) { /* closed by sweep/shutdown or network error */
                    } catch (_: OutOfMemoryError) { try { flow.sock.close() } catch (_: Exception) {} }   /* heap OOM in this reader: end this flow only */
                } } catch (e: OutOfMemoryError) {
                    /* no thread for the reader: the open fails (the seam closes the socket), never take the tun loop down */
                    if (!com.ytfocus.app.proxy.isThreadStartFailure(e)) throw e
                    throw java.util.concurrent.RejectedExecutionException("no thread for the udp reader")
                }
            },
            { sock -> try { sock.close() } catch (_: Exception) {} },
            { name -> Log.w(TAG, "udp flow open failed: " + name) },   /* no message or trace: they can carry the remote address */
        )
    }
    @Volatile private var lastSrcIp: ByteArray? = null
    @Volatile private var establishedDualStack = false
    @Volatile private var latestLinkV4 = false
    private val rebuildPending = java.util.concurrent.atomic.AtomicBoolean(false)
    /** The supported browsers that were usable when the tun was built (its addAllowedApplication list). */
    @Volatile private var establishedBrowsers: Set<String> = emptySet()
    @Volatile private var pkgReceiver: android.content.BroadcastReceiver? = null

    /* Debounced, rate limited rebuild of the tun when the network gained or lost IPv4 (the tun was built for the other case). Only while the watchdog is armed: it starts the filter again within seconds. */
    private fun checkLinkChange() {
        if (!RebuildGate.shouldTearDownOnLinkChange(Watchdog.isArmed(this), establishedDualStack, latestLinkV4, stopRequested)) return
        if (!rebuildPending.compareAndSet(false, true)) return
        Log.w(TAG, "IPv4 availability of the network changed; rebuilding the tun through the watchdog")
        val ep = epoch.current()
        thread(name = "ytfocus-netchange") {
            try {
                Thread.sleep(RebuildGate.waitMs(lastRebuildAt, System.currentTimeMillis()))
                val nowV4 = underlyingHasV4()
                latestLinkV4 = nowV4
                if (epoch.isCurrent(ep) && RebuildGate.shouldTearDownOnLinkChange(Watchdog.isArmed(this), establishedDualStack, nowV4, stopRequested)) {
                    lastRebuildAt = System.currentTimeMillis()
                    /* start again in seconds, not at the next minute tick */
                    Watchdog.schedule(this, RebuildGate.RESTART_MS)
                    tearDown(onlyRun = ep)
                }
            } catch (_: InterruptedException) {
            } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("rebuild thread", e)   /* the gate is reset below; the next link or browser change tries again */
            } finally { rebuildPending.set(false) }
        }
    }

    /* A supported browser was installed, removed, enabled or disabled after the tun was built: it is not in (or still in) the allowed list, so it bypasses the VPN until the next start. Same debounce, rate limit and flag as the link rebuild. */
    private fun checkBrowserChange() {
        if (stopRequested || !tunRunning) return
        if (!RebuildGate.shouldTearDownOnBrowserChange(Watchdog.isArmed(this), stopRequested, establishedBrowsers, usableBrowsers())) return
        if (!rebuildPending.compareAndSet(false, true)) return
        Log.w(TAG, "a supported browser changed (installed, removed, enabled or disabled); rebuilding the tun through the watchdog")
        val ep = epoch.current()
        thread(name = "ytfocus-browserchange") {
            try {
                Thread.sleep(RebuildGate.waitMs(lastRebuildAt, System.currentTimeMillis()))
                if (epoch.isCurrent(ep) && RebuildGate.shouldTearDownOnBrowserChange(Watchdog.isArmed(this), stopRequested, establishedBrowsers, usableBrowsers())) {
                    lastRebuildAt = System.currentTimeMillis()
                    Watchdog.schedule(this, RebuildGate.RESTART_MS)
                    tearDown(onlyRun = ep)
                }
            } catch (_: InterruptedException) {
            } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("rebuild thread", e)   /* the gate is reset below; the next link or browser change tries again */
            } finally { rebuildPending.set(false) }
        }
    }

    /** The packages the tun should cover now: the user's picker choice among the browsers that are installed here. */
    private fun usableBrowsers(): Set<String> =
        BrowserSelection.effective(BrowserPrefs.get(this), Browsers.installed(packageManager)).toSet()

    /** Registered while the filter runs (the package broadcasts cannot be declared in the manifest on Android 8+): a replace shows as REMOVED then ADDED, and the check after the debounce sees the same set again. */
    private fun registerPackageWatch() {
        if (pkgReceiver != null) return
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { Uncaught.guard("package watch") { if (BrowserSet.relevant(i.data?.schemeSpecificPart)) checkBrowserChange() } }
        }
        val f = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_CHANGED); addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED) else registerReceiver(r, f)
            pkgReceiver = r
        } catch (e: Exception) { Log.w(TAG, "package watch not registered", e) }
    }

    private fun unregisterPackageWatch() {
        val r = pkgReceiver; pkgReceiver = null
        if (r != null) runCatching { unregisterReceiver(r) }
    }

    /* All link addresses and routes, stacked links included: on an IPv6-only 464XLAT network the IPv4 side is a stacked clat link. A default route is IPv4 by its destination, not by its gateway. */
    private fun linkHasV4(lp: android.net.LinkProperties): Boolean = VpnPlan.hasV4(
        allLinkAddressesOf(lp).map { it.address.hostAddress ?: "" },
        allRoutesOf(lp).filter { it.isDefaultRoute }.map { it.destination.address is java.net.Inet4Address })

    /* getAllLinkAddresses/getAllRoutes (stacked links included) are not in the public SDK: ask for them by name, fall back to the public lists. */
    @Suppress("UNCHECKED_CAST", "DiscouragedPrivateApi")
    private fun allLinkAddressesOf(lp: android.net.LinkProperties): List<android.net.LinkAddress> = try {
        android.net.LinkProperties::class.java.getMethod("getAllLinkAddresses").invoke(lp) as List<android.net.LinkAddress>
    } catch (_: Throwable) { lp.linkAddresses }
    @Suppress("UNCHECKED_CAST", "DiscouragedPrivateApi")
    private fun allRoutesOf(lp: android.net.LinkProperties): List<android.net.RouteInfo> = try {
        android.net.LinkProperties::class.java.getMethod("getAllRoutes").invoke(lp) as List<android.net.RouteInfo>
    } catch (_: Throwable) { lp.routes }

    /** The network the browser really uses (our own app is not in the allowed list, so its default network is not the tun). Unknown or any error: dual-stack (VpnPlan.dualStackFor), so IPv6 cannot go around the tun. */
    private fun underlyingHasV4(): Boolean = try {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val lp = cm.activeNetwork?.let { cm.getLinkProperties(it) }
        VpnPlan.dualStackFor(lp != null, lp != null && linkHasV4(lp))
    } catch (_: Exception) { VpnPlan.dualStackFor(false, false) }
    private val icmp6Limit = TokenBucket(100, 200)

    private fun u16(b: ByteArray, off: Int) =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v shr 8).toByte()
        b[off + 1] = (v and 0xFF).toByte()
    }

    private fun ipChecksum(b: ByteArray, off: Int, len: Int): Int = PacketBuild.ipChecksum(b, off, len)

    private fun buildUdpPacket(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray =
        PacketBuild.buildUdpPacket(srcIp, dstIp, srcPort, dstPort, payload)

    private fun buildIcmpUnreachable(orig: ByteArray, ihl: Int, n: Int): ByteArray = PacketBuild.buildIcmpUnreachable(orig, ihl, n)

    /** A tearDown on another thread ran during this start (its gate is spent): close what this start opened and keep isRunning false. */
    private fun abortStaleStart() {
        Log.w(TAG, "a tearDown ran while this start was opening; closing what it opened")
        tunRunning = false
        runCatching { netCallback?.let { (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).unregisterNetworkCallback(it) } }
        netCallback = null
        unregisterPackageWatch()
        runCatching { vpnInterface?.close() }
        vpnInterface = null
        isRunning.value = false
    }

    /** [stopStartId]: the Stop intent's start id. stopSelf(id) is ignored when a newer Start already arrived, so a fast Stop then Start is not killed by the earlier stop. */
    private fun tearDown(stopStartId: Int? = null, onlyRun: Int? = null) {
        if (!tearDownGate.beginFor(onlyRun, epoch)) { Log.i(TAG, "tearDown already done for this run"); return }
        Log.w(TAG, "tearDown", Exception("tearDown caller trace"))
        epoch.bump()
        val gen = startGen.get()
        val tun = tunThread   /* this run's: the join below comes after the fd step, when a new start may already have set the field to ITS thread */
        tunRunning = false
        /* every effect is its own step: proxy.stop() throwing must not leave the tunnel up and isRunning true */
        val t = TearDownSteps { name, e -> Log.e(TAG, "tearDown step $name failed", e) }
        t.step("ca") { com.ytfocus.app.proxy.CaTrustState.onFilterStopped() }   /* no PAUSED note for a filter that is off */
        t.step("netcb") {
            try { netCallback?.let { (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).unregisterNetworkCallback(it) } }
            finally { netCallback = null }
        }
        t.step("pkgwatch") { unregisterPackageWatch() }
        t.step("health") { stopHealthCheck() }   /* before the tunnel closes: a check that fires during the teardown must not ask for another rebuild */
        t.step("proxy") { proxy?.stop() }
        t.step("proxyThread") { proxyThread?.interrupt() }
        t.step("tunfd") { try { vpnInterface?.close() } finally { vpnInterface = null } }
        t.step("tunthread") {
            try { if (tun !== Thread.currentThread()) tun?.join(500) } finally { if (StartRace.tearDownMayFinish(gen, startGen.get())) tunThread = null }
        }
        t.step("foreground") { if (StartRace.tearDownMayFinish(gen, startGen.get())) stopForeground(STOP_FOREGROUND_REMOVE) }
        t.step("stopSelf") { if (StartRace.tearDownMayFinish(gen, startGen.get())) { val id = StopTarget.id(stopStartId, lastStartId); if (id != null) stopSelf(id) else stopSelf() } }
        t.step("isRunning") { if (StartRace.tearDownMayFinish(gen, startGen.get())) { isRunning.value = false; tunUp.value = false } }
    }

    /* The user swiped the app from Recents. The service stays (stopWithTask=false); a maker that kills the process anyway is
       covered by the watchdog, so pull its next alarm forward from 60 s to a few seconds. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        Uncaught.guard("onTaskRemoved") { TaskRemovedPolicy.rescheduleMs(isRunning.value, stopRequested, Watchdog.isArmed(this))?.let { Watchdog.schedule(this, it) } }
        super.onTaskRemoved(rootIntent)
    }

    /* Another VPN took over, or the user revoked the permission. */
    override fun onRevoke() {
        Log.w(TAG, "onRevoke")
        life("onRevoke running=${isRunning.value} tun=${vpnInterface != null} stopReq=$stopRequested")
        /* the user may have turned always-on off: re-read the flags the system holds for this service */
        if (android.os.Build.VERSION.SDK_INT >= 29) runCatching { AlwaysOn.record(this, isAlwaysOn, isLockdownEnabled) }
        /* read before disarm/tearDown: vpnInterface is still set while a start is opening the tunnel */
        Watchdog.disarm(this)
        notifyStoppedIfUnexpected(revoked = true)
        /* lockdown still ours: the browser has no network and the disarmed watchdog will not say why. After the disarm, which clears id 5. */
        if (runCatching { AlwaysOn.status(this, packageName).lockdown }.getOrDefault(false)) runCatching { WatchdogRestart.lockdownStuck({ StopAlert.showLockdownStuck(this) }, Watchdog.lockdownFlag(this), force = true) }
        super.onRevoke()
        /* The system has closed the tun fd. Without a tearDown the service
           stayed half-alive: isRunning stuck true in the UI and the DNS pool
           shut down by the exiting tun loop, so a later Start in the same
           process came up with DNS dead. */
        tearDown()
    }

    /* The filter went off without the user pressing Stop: say so, because the
       browser now connects directly and unfiltered. */
    private fun notifyStoppedIfUnexpected(revoked: Boolean = false, ep: Int? = null) {
        val warn = if (revoked) StopPolicy.shouldWarnOnRevoke(stopRequested, isRunning.value, vpnInterface != null) else StopPolicy.shouldWarn(stopRequested, isRunning.value)
        if (!warn) return
        if (ep != null && !epoch.isCurrent(ep)) { life("notify(2) skipped, stale run"); return }   /* before stopRequested: a stale caller must not stop the new run */
        stopRequested = true
        try {
            val c = L10n.wrap(this)
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL_ID, c.getString(R.string.notif_channel_alerts), NotifChannels.ALERTS_IMPORTANCE).apply { description = c.getString(R.string.notif_channel_alerts_desc) }
            )
            val openApp = NotifTargets.pending(this, NotifTargets.HOME, start = true)
            if (ep != null && !epoch.isCurrent(ep)) { life("notify(2) skipped, stale run (late)"); return }
            life("notify(2) posted")
            nm.notify(2, Notification.Builder(this, ALERT_CHANNEL_ID)
                .setContentTitle(c.getString(R.string.alert_stopped_title))
                .setContentText(c.getString(R.string.alert_stopped_text))
                .setSmallIcon(R.drawable.ic_stat)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)   /* a crash and restart loop re-posts id 2: the later posts stay silent while it is shown */
                .setStyle(Notification.BigTextStyle().bigText(c.getString(R.string.alert_stopped_text)))
                .build())
        } catch (e: Exception) { Log.w(TAG, "alert notify failed", e) }
    }

    /* After a reboot or process death the system can forget the VPN consent: establish() then
       fails and the browser connects unfiltered with no visible sign. Say how to turn it back on. */
    private fun notifyConsentMissing() {
        try {
            val c = L10n.wrap(this)
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(INFO_CHANNEL_ID, c.getString(R.string.notif_channel_info), NotifChannels.INFO_IMPORTANCE).apply { description = c.getString(R.string.notif_channel_info_desc) }
            )
            val openApp = NotifTargets.pending(this, NotifTargets.HOME, start = true)
            nm.notify(3, Notification.Builder(this, INFO_CHANNEL_ID)
                .setContentTitle(c.getString(R.string.alert_consent_title))
                .setContentText(c.getString(R.string.alert_consent_text))
                .setSmallIcon(R.drawable.ic_stat)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)   /* a repeat start that fails for consent re-posts id 3 on the DEFAULT info channel: no second sound while it is shown */
                .setStyle(Notification.BigTextStyle().bigText(c.getString(R.string.alert_consent_text)))
                .build())
        } catch (e: Exception) { Log.w(TAG, "consent notify failed", e) }
    }

    /* System start (Always-on, sticky restart): nobody is looking at Home. */
    /** System start (always-on): no screen is open. Uses the shared StopAlert (id 2, notif-flow's channel and tap target) instead of consent-flow's own id-4 notification, which collided with NOALARM_ID = 4. */
    private fun notifyCaFailed() {
        /* once per episode (its own flag, cleared by a successful start): a start that fails again must not post it again */
        try { WatchdogRestart.caFailedAlert({ StopAlert.showCaFailed(this) }, Watchdog.caAlertFlag(this)) } catch (e: Exception) { Log.w(TAG, "ca-failed notify failed", e) }
    }

    override fun onDestroy() {
        Log.w(TAG, "onDestroy")
        life("onDestroy running=${isRunning.value} tun=${vpnInterface != null} stopReq=$stopRequested")
        configJob?.coroutineContext?.get(kotlinx.coroutines.Job)?.cancel()
        /* the system ended a running service: same quick restart as a crash (nothing to do when the user, a revoke or a rebuild already tore it down: isRunning is false or the watchdog is off) */
        CrashRestart.delayMs(Watchdog.isArmed(this), isRunning.value, stopRequested, Watchdog.downCount(this), runCatching { AlwaysOn.status(this, packageName).lockdown }.getOrDefault(false))?.let { Watchdog.schedule(this, it); if (stopRequested) Watchdog.disarm(this) }
        notifyStoppedIfUnexpected()
        tearDown()
        super.onDestroy()
    }
}
/* The pure decisions inside openUdpFlow, dnsQueryForTcp and systemDnsServers, lifted out of the service
   (unchanged behavior) so a unit test can drive them directly: the service around them is Android/socket-bound. */
internal fun v4Bytes(ip: Int): ByteArray =
    byteArrayOf((ip ushr 24).toByte(), (ip ushr 16).toByte(), (ip ushr 8).toByte(), ip.toByte())

/** UDP first; on a TC (truncated) reply ask again over TCP, falling back to the truncated UDP reply when TCP fails. */
internal fun dnsTcpFallback(udp: () -> ByteArray?, tcp: () -> ByteArray?): ByteArray? {
    val r = udp() ?: return null
    if (r.size < 4 || (r[2].toInt() and 0x02) == 0) return r
    return tcp() ?: r
}

/** IPv4 DNS addresses only, first occurrence wins. */
internal fun pickSystemDns(addrs: List<java.net.InetAddress>): List<String> =
    addrs.filterIsInstance<java.net.Inet4Address>().mapNotNull { it.hostAddress }.distinct()
