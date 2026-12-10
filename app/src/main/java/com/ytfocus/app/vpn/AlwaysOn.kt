package com.ytfocus.app.vpn

import android.content.Context

/* Android's "Always-on VPN" (+ "Block connections without VPN") makes the
   system itself restart this service after process death and forbids any
   bypass while it is down - the only setup that survives force-stops and
   reboots without gaps. The app cannot set it; it can only detect and link. */
object AlwaysOn {
    data class Status(val enabled: Boolean, val lockdown: Boolean)

    /** Pure: true when the system always-on entry points at [pkg]. */
    fun isEnabled(alwaysOnApp: String?, pkg: String): Boolean = alwaysOnApp == pkg

    /** Pure: lockdown flag parse ("1" = on). */
    fun isLockdown(value: String?): Boolean = value == "1"

    enum class StopAction { STOP, OPEN_VPN_SETTINGS }
    /** Always-on: the system restarts the service and Settings owns it, so Stop would not last. Send the user to VPN settings (dev guide: disable UI that disconnects an always-on VPN). */
    fun stopAction(s: Status): StopAction = if (s.enabled) StopAction.OPEN_VPN_SETTINGS else StopAction.STOP

    const val MAX_AGE_MS = 24L * 3_600_000L
    /** Pure: a recorded flag is trusted while the service runs (the system tells it on every start and on revoke); when stopped it expires after 24 h. */
    fun isFresh(recordedAt: Long, now: Long, running: Boolean, recorded: Boolean = true): Boolean =
        recorded && (running || now - recordedAt < MAX_AGE_MS)
    /** A stale always-on flag is dropped, but lockdown stays: it blocks the network for as long as the system setting is on, whether or not the service runs. */
    fun applyFreshness(s: Status, fresh: Boolean): Status = if (fresh) s else Status(false, s.lockdown)

    private const val PREFS = "always_on"

    /* Settings.Secure.always_on_vpn_app is @hide and unreadable for apps on
       Android 12+ (SecurityException). The only legal source is
       VpnService.isAlwaysOn()/isLockdownEnabled() from inside our own service,
       so the service records them here each time it starts (the system
       restarts it whenever the user changes the setting). */
    fun record(ctx: Context, enabled: Boolean, lockdown: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", enabled).putBoolean("lockdown", lockdown).putLong("at", System.currentTimeMillis()).commit()
    }

    fun status(ctx: Context, @Suppress("UNUSED_PARAMETER") pkg: String, running: Boolean = true): Status {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val s = Status(SafePrefs.bool(p, "enabled", false), SafePrefs.bool(p, "lockdown", false))
        return applyFreshness(s, isFresh(SafePrefs.long(p, "at", 0L), System.currentTimeMillis(), running, recorded = p.contains("at")))
    }
}

/** Home line for "Block connections without VPN": with the filter off the browser has no network, and the user must know why and where to turn it off. */
object LockdownNote {
    /** [lockdown]: recorded by the service when it last started. [running]: the filter is on. [watchdogArmed]: the watchdog is still retrying (a transient stop); only a stop the user chose, or a given-up start, shows the line. [consecutiveDown]: restarts that failed in a row; from LockdownEscape.AFTER the phone is offline for good, so the line shows even while armed. */
    fun show(lockdown: Boolean, running: Boolean, watchdogArmed: Boolean, consecutiveDown: Int = 0): Boolean = lockdown && !running && (!watchdogArmed || consecutiveDown >= LockdownEscape.AFTER)
}

/** With "Block connections without VPN" a service that keeps failing to start leaves the phone offline: after this many failed restarts in a row, tell the user how to get out. */
object LockdownEscape {
    const val AFTER = 3
    fun shouldAlert(lockdown: Boolean, consecutiveDown: Int): Boolean = lockdown && consecutiveDown >= AFTER
}
