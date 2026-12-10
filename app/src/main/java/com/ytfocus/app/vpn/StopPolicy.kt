package com.ytfocus.app.vpn

object StopPolicy {
    /** Warn only when a running filter stops without the user asking for it. */
    fun shouldWarn(stopRequested: Boolean, wasRunning: Boolean): Boolean = wasRunning && !stopRequested

    /** The system or another VPN took the tunnel: warn when we were running OR the tun was already open (a revoke while the start is still opening it, before isRunning turns true), unless the user asked to stop. */
    fun shouldWarnOnRevoke(stopRequested: Boolean, wasRunning: Boolean, tunnelUp: Boolean): Boolean = (wasRunning || tunnelUp) && !stopRequested

    /** ACTION_STOP never calls startForeground(), so it must not be sent with startForegroundService. */
    fun needsForegroundStart(isStop: Boolean): Boolean = !isStop
}
