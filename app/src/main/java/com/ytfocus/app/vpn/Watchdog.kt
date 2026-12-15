package com.ytfocus.app.vpn

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/* Restarts the VPN service after the process was killed (kill -9, OOM). An
   alarm lives in the system, so it survives the app process dying; each fire
   restarts the service if the user left the filter on, then re-arms itself.
   The user's Stop button and onRevoke disarm it. */
object Watchdog {
    private const val PREFS = "ytf_watchdog"
    private const val KEY = "armed"
    const val INTERVAL_MS = 60_000L

    fun isArmed(ctx: Context) = SafePrefs.bool(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), KEY, false)

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 77, Intent(ctx, WatchdogReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private const val DOWN = "down"
    /** Alarms in a row that found the service down. A successful start (arm) or a running service resets it. */
    /** The current count, read only (the crash restart picks its delay from it). */
    fun downCount(ctx: Context): Int = SafePrefs.int(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), DOWN, 0)
    fun bumpDown(ctx: Context): Int {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = SafePrefs.int(p, DOWN, 0) + 1
        p.edit().putInt(DOWN, n).commit(); return n
    }
    /** Alarms in a row that found the service down (read only). */
    fun consecutiveDown(ctx: Context): Int = SafePrefs.int(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), DOWN, 0)
    fun resetDown(ctx: Context) { val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE); if (downWriteNeeded(SafePrefs.int(p, DOWN, 0), 0)) p.edit().putInt(DOWN, 0).commit() }   /* the alert flag is not touched: takeShown spends it at the next start */

    private const val NOBROWSER = "nobrowser"
    /** Watchdog starts in a row that found no usable browser. A successful start (arm) resets it. */
    fun bumpNoBrowser(ctx: Context, nowMs: Long = System.currentTimeMillis()): Int {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val prev = SafePrefs.int(p, NOBROWSER, 0)
        val last = SafePrefs.long(p, NOBROWSER_AT, 0L)
        val n = NoBrowserCount.next(prev, if (prev == 0) null else last, nowMs)
        if (NoBrowserCount.shouldStore(prev, n, last, nowMs)) p.edit().putInt(NOBROWSER, n).putLong(NOBROWSER_AT, nowMs).commit()
        return n
    }
    private const val NOBROWSER_AT = "nobrowser_at"
    private const val CA_ALERTED = "cafailed_alerted"
    /** The CA-failed notice has its own flag: the stopped / fgsRefused alert must not swallow it. arm ends the episode. */
    internal fun caAlertFlag(ctx: Context): EpisodeFlag = object : EpisodeFlag {
        private val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        override var shown: Boolean
            get() = SafePrefs.bool(p, CA_ALERTED, false)
            set(v) { flagWrite(p, CA_ALERTED, v) }
    }

    private const val ALERTED = "alerted"
    private const val CAFAIL = "cafail"
    /** CA could not be loaded: failures in a row. A successful start (arm) resets it. */
    fun bumpCaFail(ctx: Context): Int {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = SafePrefs.int(p, CAFAIL, 0) + 1
        p.edit().putInt(CAFAIL, n).commit(); return n
    }
    /** Stored in the same prefs as the down counter: resetDown and arm end the episode and clear it. */
    internal fun alertFlag(ctx: Context): EpisodeFlag = object : EpisodeFlag {
        private val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        override var shown: Boolean
            get() = SafePrefs.bool(p, ALERTED, false)
            set(v) { flagWrite(p, ALERTED, v) }
    }

    private const val LOCKDOWN_ALERTED = "lockdown_alerted"
    /** Own flag for the "network is blocked" notice (id 5): a running tick or a Stop ends the episode. */
    fun lockdownFlag(ctx: Context): EpisodeFlag = object : EpisodeFlag {
        private val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        override var shown: Boolean
            get() = SafePrefs.bool(p, LOCKDOWN_ALERTED, false)
            set(v) { flagWrite(p, LOCKDOWN_ALERTED, v) }
    }

    private const val IPV6_ALERTED = "ipv6_alerted"
    /** Own flag for the IPv6-only notice: a Stop (disarm) ends the episode. */
    fun ipv6Flag(ctx: Context): EpisodeFlag = object : EpisodeFlag {
        private val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        override var shown: Boolean
            get() = SafePrefs.bool(p, IPV6_ALERTED, false)
            set(v) { flagWrite(p, IPV6_ALERTED, v) }
    }

    private const val NOALARM_ALERTED = "noalarm_alerted"
    /** Own flag for the "no restart alarm" alert: a successful start must not end it, only a successful schedule or the user's Stop. */
    fun noAlarmFlag(ctx: Context): EpisodeFlag = object : EpisodeFlag {
        private val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        override var shown: Boolean
            get() = SafePrefs.bool(p, NOALARM_ALERTED, false)
            set(v) { flagWrite(p, NOALARM_ALERTED, v) }
    }

    /** A start that worked also records the user choice as on ([USER_ON]): the only ways to be running are a Start, an
     *  update, a reboot or Always-on, and only a Stop clears it. So an install that predates the flag is seeded on its
     *  first successful start instead of reading as "never chose".
     *  [resetDown] false for a start the watchdog (or the system) made itself: a service that starts and crashes again must not restart the back-off from 1 minute every time; a tick that finds it running resets the count. */
    fun arm(ctx: Context, resetDown: Boolean = true) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, true).putBoolean(USER_ON, true).apply { if (resetDown) putInt(DOWN, 0) }.putBoolean(ALERTED, false).putBoolean(CA_ALERTED, false).putLong(NOBROWSER_AT, 0L).putInt(CAFAIL, 0).putInt(NOBROWSER, 0).commit()
        schedule(ctx)
    }

    private const val USER_ON = "user_on"
    /** The user's own last choice: written only where the user makes it (a Start they pressed, a Stop), never by a disarm
     *  that was not theirs. Synchronous on purpose: a receiver reads it and receivers here do no async work. */
    fun setUserOn(ctx: Context, on: Boolean) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(USER_ON, on).commit() }
    fun userLeftItOn(ctx: Context): Boolean = SafePrefs.bool(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), USER_ON, false)

    fun disarm(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, false).putBoolean(NOALARM_ALERTED, false).putBoolean(IPV6_ALERTED, false).putBoolean(LOCKDOWN_ALERTED, false).commit()
        StopAlert.clearNoAlarm(ctx)
        /* the reasons for these two notices end with a Stop or a give-up; the no-browser start posts its own after this disarm */
        StopAlert.clearBrowserMissing(ctx)
        StopAlert.clearIpv6Only(ctx)
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx))
        RestartAlarm.set(0L)
        StopAlert.clearLockdownStuck(ctx)
    }

    @android.annotation.SuppressLint("MissingPermission")
    internal fun schedule(ctx: Context, delayMs: Long = INTERVAL_MS, preferExact: Boolean = true): AlarmKind {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val at = android.os.SystemClock.elapsedRealtime() + delayMs   /* not the wall clock: a user changing the date must not move the restart */
        val kind = scheduleAlarm(android.os.Build.VERSION.SDK_INT, { android.os.Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms() },
            { am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi(ctx)) },
            { am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi(ctx)) }, preferExact)
        if (kind != AlarmKind.NONE) RestartAlarm.set(at)   /* the newest alarm: a tick dispatched before it must not replace it */
        if (kind == AlarmKind.NONE) {
            val n = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).let { p -> (SafePrefs.int(p, "noalarm", 0) + 1).also { p.edit().putInt("noalarm", it).commit() } }
            Log.e("YTFocus", "watchdog: no alarm could be set (#$n); it will not restart the filter")
        } else if (kind != AlarmKind.EXACT && preferExact) Log.w("YTFocus", "watchdog alarm is $kind: Doze may delay it and a start from an inexact alarm can be refused")
        /* every caller of schedule() gets the notice, not only the ones that wrap it: arm() after a start that worked, the crash, rebuild and task-removed restarts dropped the kind, so a running filter with no restart alarm said nothing. Same once-per-episode flag as the callers that also wrap it. */
        WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, noAlarmFlag(ctx), kind) { StopAlert.clearNoAlarm(ctx) }
        return kind
    }
}

class WatchdogReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!Watchdog.isArmed(ctx)) return
        Uncaught.guard("watchdog receiver", onFail = { runCatching { Watchdog.schedule(ctx, Watchdog.INTERVAL_MS) } }) {
        if (YtVpnService.isRunning.value) { Watchdog.resetDown(ctx); StopAlert.clearLockdownStuck(ctx); Watchdog.lockdownFlag(ctx).shown = false; WatchdogRestart.onTickRunning(Watchdog.alertFlag(ctx)) { StopAlert.clear(ctx) }; val plan = WatchdogInterval.plan(running = true, armed = true, lockdown = AlwaysOn.status(ctx, ctx.packageName).lockdown) ?: return; if (RestartAlarm.newerPending(android.os.SystemClock.elapsedRealtime())) return; /* a restart alarm was set after this tick fired (crash, rebuild): leave it, do not put the 5 minute tick over it */ WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, Watchdog.noAlarmFlag(ctx), Watchdog.schedule(ctx, plan.delayMs, plan.exact)) { StopAlert.clearNoAlarm(ctx) }; return }   /* healthy: slow 5 min exact tick; lockdown keeps 60 s */
        val lockdown = AlwaysOn.status(ctx, ctx.packageName).lockdown
        val down = Watchdog.bumpDown(ctx)
        val next = Watchdog.schedule(ctx, WatchdogBackoff.delayMs(down, lockdown))
        if (LockdownEscape.shouldAlert(lockdown, down)) WatchdogRestart.lockdownStuck({ StopAlert.showLockdownStuck(ctx) }, Watchdog.lockdownFlag(ctx))   /* the network stays blocked: say how to leave lockdown */
        WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, Watchdog.noAlarmFlag(ctx), next) { StopAlert.clearNoAlarm(ctx) }   /* no next alarm: the watchdog dies after this start, say so once */
        Log.w("YTFocus", "watchdog: service not running, restarting")
        /* a refused start leaves the browser unfiltered with no sign: say so */
        if (!WatchdogRestart.attempt({ ctx.startForegroundService(Intent(ctx, YtVpnService::class.java).putExtra(YtVpnService.EXTRA_FROM_WATCHDOG, true)) }, { StopAlert.show(ctx) }, Watchdog.alertFlag(ctx)))
            Log.w("YTFocus", "watchdog restart failed; alert shown")
        }
    }
}

/* An upgrade force-stops the app and the system clears its alarms. Re-arm so
   the watchdog restarts the filter after an update exactly as after a reboot. */
class ReplaceReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Uncaught.guard("replace receiver") {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        bootLikeStart(ctx, "package replaced") { replaceStart(ctx) }
        }
    }

    private fun replaceStart(ctx: Context) {
        Log.i("YTFocus", "package replaced: filter was on, starting")
        Watchdog.resetDown(ctx)   /* a back-off counted before the update must not slow the first retry after it */
        BootStart.run(true, { ctx.startForegroundService(Intent(ctx, YtVpnService::class.java).putExtra(YtVpnService.EXTRA_FROM_BOOT, true)) }, { WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, Watchdog.noAlarmFlag(ctx), Watchdog.schedule(ctx, BOOT_RESTART_MS)) { StopAlert.clearNoAlarm(ctx) } })   /* start now; refused -> alarm, and no alarm = no restart: say so */
    }
}

/* Alarms do not survive a reboot. If the filter was on before shutdown, start the service at once:
   BOOT_COMPLETED is exempt from the background FGS limits and the Android 15 list of refused types
   (dataSync, camera, mediaPlayback, phoneCall, mediaProjection, microphone) does not include
   systemExempted/specialUse. If the start throws, fall back to a short alarm. The VPN permission
   the user granted persists across reboots. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Uncaught.guard("boot receiver") {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        bootLikeStart(ctx, "boot") { bootStart(ctx) }
        }
    }

    /** Start now; a refused start falls back to the 20 s alarm, and no alarm means no restart: say so. */
    private fun bootStart(ctx: Context) {
        Log.i("YTFocus", "boot: filter was on, starting")
        Watchdog.resetDown(ctx)   /* a back-off counted before the reboot must not slow the first retry after it */
        BootStart.run(true, { ctx.startForegroundService(Intent(ctx, YtVpnService::class.java).putExtra(YtVpnService.EXTRA_FROM_BOOT, true)) }, { WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, Watchdog.noAlarmFlag(ctx), Watchdog.schedule(ctx, BOOT_RESTART_MS)) { StopAlert.clearNoAlarm(ctx) } })   /* start now; refused -> alarm, and no alarm = no restart: say so */
    }
}

/** The one decision a reboot and an app update both make, so they cannot drift apart.
 *  [Watchdog.isArmed] answers at once from the prefs the last successful start wrote, and [Watchdog.userLeftItOn] is the
 *  user's own last choice: a disarm that was not their Stop (no usable browser for a moment, CA unreadable, another VPN
 *  took the tunnel) leaves it on, and the filter must still come back without them opening the app. A Stop and a fresh
 *  install never start. Synchronous on purpose: receivers in this app do no async work (tools/scope-cancel-sweep-test.js). */
private fun bootLikeStart(ctx: Context, where: String, start: (Context) -> Unit) {
    if (bootStartAllowed(armed = Watchdog.isArmed(ctx), userLeftItOn = Watchdog.userLeftItOn(ctx))) { start(ctx); return }
    Log.i("YTFocus", "$where: filter was off (the user stopped it, or it was never set up), not starting")
}

/** Which alarm kind the watchdog gets. An exact alarm is only available with the permission; if the system refuses it the watchdog must still be scheduled (inexact), never silently dropped. */
enum class AlarmKind { EXACT, INEXACT, NONE }

internal fun scheduleAlarm(sdk: Int, canExact: () -> Boolean, exact: () -> Unit, inexact: () -> Unit, preferExact: Boolean = true): AlarmKind {
    val may = preferExact && (sdk < 31 || runCatching(canExact).getOrDefault(false))
    /* SecurityException: permission revoked between the check and the call. IllegalStateException: too many alarms. Anything else too: never escape into a receiver. */
    if (may) { try { exact(); return AlarmKind.EXACT } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("scheduleAlarm.exact", e) } }
    return try { inexact(); AlarmKind.INEXACT } catch (_: Exception) { AlarmKind.NONE }
}

/** After a reboot or an app update the system has dropped our alarm: restart in this many ms, or null when the user had the filter off. */
internal const val BOOT_RESTART_MS = 20_000L
internal fun bootRestartDelayMs(armed: Boolean): Long? = if (armed) BOOT_RESTART_MS else null

/** Whether the filter comes back after a reboot: the watchdog was armed, or the user's own last choice says on.
 *  [userLeftItOn] true = the user left it on (also after a disarm that was not their Stop: browser missing, CA unreadable,
 *  another VPN took the tunnel), false = the user pressed Stop or never chose (a fresh install: nothing to start).
 *  Armed alone is not enough: those disarms clear it while the choice stays on, and then a reboot left the filter down
 *  until the user opened the app. */
internal fun bootStartAllowed(armed: Boolean, userLeftItOn: Boolean): Boolean = armed || userLeftItOn

/** The app was opened while the watchdog says "filter on" but the service is not running (the OEM force-stopped it and the system dropped the alarm): restart in this many ms, else null. */
internal fun rearmDelayMs(armed: Boolean, running: Boolean): Long? = if (running) null else bootRestartDelayMs(armed)

/** Retry delay after [consecutiveDown] alarms that found the service down: 1, 2, 4, 8, then 10 minutes. */
object WatchdogBackoff {
    const val MAX_MS = 10 * 60_000L
    /** [lockdown]: with "Block connections without VPN" the browser has no network while the service is down, so retry every INTERVAL_MS, never the long back-off. */
    fun delayMs(consecutiveDown: Int, lockdown: Boolean = false): Long {
        if (lockdown) return Watchdog.INTERVAL_MS
        val shift = (consecutiveDown - 1).coerceIn(0, 10)
        return minOf(MAX_MS, Watchdog.INTERVAL_MS shl shift)
    }
}

internal object BootStart {
    /** Start now; on any refusal use [fallback] (the alarm). Never throws: a receiver that throws is killed with the process work lost. */
    fun run(armed: Boolean, start: () -> Unit, fallback: () -> Unit) {
        if (!armed) return
        try { start() } catch (_: Exception) { try { fallback() } catch (_: Exception) { } }
    }
}

internal object TaskRemovedPolicy {
    const val SOON_MS = 5_000L
    /** Next watchdog alarm after the user swiped the app away, or null for no change (user stopped it, watchdog off, not running). */
    fun rescheduleMs(running: Boolean, stopRequested: Boolean, armed: Boolean): Long? =
        if (running && !stopRequested && armed) SOON_MS else null
}

/* The exact-alarm permission (SCHEDULE_EXACT_ALARM, API 31-32) was granted again or changed. Revoking it force-stops the app and the system drops the
   watchdog alarm; the app stays dead until opened. This broadcast is the first chance to re-arm it. */
class ExactAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Uncaught.guard("exact alarm receiver") {
        if (!exactAlarmActions.contains(intent.action)) return
        val delay = rearmDelayMs(Watchdog.isArmed(ctx), YtVpnService.isRunning.value) ?: return
        Log.i("YTFocus", "exact alarm permission changed: filter was on, scheduling restart")
        WatchdogRestart.noAlarm({ StopAlert.showNoAlarm(ctx) }, Watchdog.noAlarmFlag(ctx), Watchdog.schedule(ctx, delay)) { StopAlert.clearNoAlarm(ctx) }   /* no alarm = no restart: say so */
        }
    }
}

internal val exactAlarmActions = setOf(
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_GRANTED")

/** The next watchdog alarm. A healthy running service needs only a slow tick (the process dying is the one case the watchdog covers); a down service or a lockdown (no network without the VPN) keeps the 60 s exact tick, and the back-off still applies when down. */
internal object WatchdogInterval {
    const val RUNNING_MS = 5 * 60_000L
    /** Exact: an inexact alarm may not be allowed to start the foreground service after a process kill (the one case the watchdog serves). Main's call (22:27). Flip to false only if the rig case in docs/RIG_TESTS.md passes with an inexact alarm. */
    const val RUNNING_EXACT = true
    class Plan(val delayMs: Long, val exact: Boolean)
    /** null = no alarm (not armed). [consecutiveDown] only matters when not running. */
    fun plan(running: Boolean, armed: Boolean, lockdown: Boolean, consecutiveDown: Int = 1): Plan? = when {
        !armed -> null
        lockdown -> Plan(Watchdog.INTERVAL_MS, true)
        running -> Plan(RUNNING_MS, RUNNING_EXACT)
        else -> Plan(WatchdogBackoff.delayMs(consecutiveDown, false), true)
    }
}

/** The tick that finds the service running resets the down counter every minute: write (a synchronous disk commit) only when the stored value differs. */
internal fun downWriteNeeded(stored: Int, next: Int): Boolean = stored != next

/** Same rule for the episode flags: the healthy tick clears two of them every 5 minutes, and a SharedPreferences commit is a synchronous file write, so a set to the value already stored must not write (2 commits per tick is 576 a day for nothing; see docs/BATTERY_WAKEUPS.md). */
internal fun flagWriteNeeded(stored: Boolean, next: Boolean): Boolean = stored != next
internal fun flagWrite(p: android.content.SharedPreferences, key: String, v: Boolean) {
    if (flagWriteNeeded(SafePrefs.bool(p, key, false), v)) p.edit().putBoolean(key, v).commit()
}

/** A start the user asked for (app Start button): it ends a down episode. A watchdog start, a sticky restart (null intent) and Always-on do not. */
internal object ArmPolicy {
    fun userStart(hasIntent: Boolean, action: String?, fromWatchdog: Boolean): Boolean = hasIntent && !fromWatchdog && action != "android.net.VpnService"
}
