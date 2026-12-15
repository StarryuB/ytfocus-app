package com.ytfocus.app.vpn

/** When the tun is rebuilt after the network gained or lost IPv4. */
object RebuildGate {
    const val DEBOUNCE_MS = 5_000L
    const val MIN_GAP_MS = 60_000L
    const val RESTART_MS = 3_000L
    /** How long to wait before re-checking the network and tearing down: at most MIN_GAP_MS, on SystemClock.elapsedRealtime() (monotonic; a wall clock set back used to stretch this into hours, so the tun was never rebuilt). */
    fun waitMs(lastRebuildAt: Long?, now: Long): Long =
        if (lastRebuildAt == null) DEBOUNCE_MS else minOf(MIN_GAP_MS, maxOf(DEBOUNCE_MS, lastRebuildAt + MIN_GAP_MS - now))

    /** A link change tears the tun down only while the watchdog is armed (it brings the filter back), no Stop is under way, and IPv4 really differs from what the tun was built for. */
    /** A supported browser was installed, removed, enabled or disabled: same gates as a link change (armed watchdog brings the filter back, no Stop under way). */
    fun shouldTearDownOnBrowserChange(armed: Boolean, stopRequested: Boolean, established: Set<String>, now: Set<String>): Boolean =
        armed && !stopRequested && BrowserSet.needsRebuild(established, now)

    fun shouldTearDownOnLinkChange(armed: Boolean, established: Boolean, now: Boolean, stopRequested: Boolean): Boolean =
        armed && !stopRequested && VpnPlan.needsRebuild(established, now)
}

/** Fallback when registerDefaultNetworkCallback fails: poll the active link this often. */
object NetPollPolicy { const val POLL_MS = 60_000L }

/** The filter went down without the user asking (tun or proxy thread died, the system destroyed the service): the next restart must not wait for the running-state tick (RUNNING_MS, 5 min). Null: the user stopped it, the watchdog is off, or nothing ran (a failed start picked its own retry in failStart). */
object CrashRestart {
    /** [consecutiveDown]: the watchdog's count of restarts in a row that found the service down (Watchdog.downCount); a run that lasted until a running tick resets it. The first crash restarts at once; a crash that repeats uses the watchdog back-off (1, 2, 4, 8, 10 minutes; 60 s under lockdown), so a fixed cause cannot restart the service every few seconds for ever. */
    fun delayMs(armed: Boolean, wasRunning: Boolean, userStopped: Boolean, consecutiveDown: Int = 0, lockdown: Boolean = false): Long? =
        if (armed && wasRunning && !userStopped) (if (consecutiveDown <= 0) RebuildGate.RESTART_MS else maxOf(RebuildGate.RESTART_MS, WatchdogBackoff.delayMs(consecutiveDown, lockdown))) else null
}

/** The browsers the VPN was built for (addAllowedApplication) against the ones it should cover now: a browser was
 *  installed, removed, enabled or disabled, or the user flipped a row in the browser picker. */
object BrowserSet {
    /** A package change that can matter: one of the supported browsers. */
    fun relevant(pkg: String?): Boolean = pkg != null && pkg in Browsers.ALLOWED
    fun needsRebuild(established: Set<String>, now: Set<String>): Boolean = BrowserSelection.needsRebuild(established, now)
}
