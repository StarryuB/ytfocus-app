package com.ytfocus.app.vpn

/** What onStartCommand was asked to do, from the intent action alone (null intent: the system, e.g. Always-on VPN or a sticky restart). */
internal object StartPolicy {
    enum class Kind { START, STOP, REFRESH }
    fun kind(action: String?): Kind = when (action) {
        YtVpnService.ACTION_STOP -> Kind.STOP
        YtVpnService.ACTION_REFRESH_NOTIF -> Kind.REFRESH
        YtVpnService.ACTION_BROWSERS_CHANGED -> Kind.REFRESH   /* a settings change while the filter runs: rebuild, never open a run */
        else -> Kind.START
    }
    /** Always-on starts the service with Intent("android.net.VpnService") (AOSP Vpn.startAlwaysOnVpn); a sticky restart gives a null intent. */
    fun isSystemStart(action: String?): Boolean = action == null || action == "android.net.VpnService"
    /** No screen is open on a system start: a CA that cannot be read needs a notification. */
    /** The user pressed Start (or tapped the alert): the "filter stopped" and "permission reset" alerts are stale from that moment, not only once establish() is done. A watchdog or boot start has no user behind it: the alert stays until the filter really runs. */
    fun clearsStaleAlertsOnAccept(fromWatchdog: Boolean, fromBoot: Boolean): Boolean = !fromWatchdog && !fromBoot
    fun alertOnCaFailure(systemStart: Boolean, retryable: Boolean = false): Boolean = systemStart && !retryable
}
