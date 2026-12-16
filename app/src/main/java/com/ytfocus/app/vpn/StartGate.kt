package com.ytfocus.app.vpn

/** Without a supported browser the VPN would cover every app, and the YouTube app would see a forged certificate it does not trust. */
internal object StartGate {
    fun mayEstablish(browserFound: Boolean): Boolean = browserFound
    /** Without consent establish() cannot succeed and nothing may open a screen from the background: notify only. */
    fun mayEstablishWithConsent(browserFound: Boolean, consentMissing: Boolean): Boolean = browserFound && !consentMissing
    /** A start refused for a missing browser must not be retried by the 60 s watchdog. */
    fun disarmsWatchdog(browserFound: Boolean): Boolean = !browserFound
    /** Chrome mid-update can look missing for a moment. A start from the watchdog disarms only when it is missing [BROWSER_MISSING_MAX] times in a row (misses count at least NoBrowserCount.MIN_GAP_MS, 5 minutes, apart, so the disarm comes about 5 minutes after the first miss); a user start disarms at once as before. */
    const val BROWSER_MISSING_MAX = 2
    /** [fromBoot]: the start after a reboot or an app update is retried by the watchdog like its own, so its first miss is not final either. */
    fun disarmsOnMissingBrowser(fromWatchdog: Boolean, missingInARow: Int, fromBoot: Boolean = false, systemStart: Boolean = false): Boolean = !(fromWatchdog || fromBoot || systemStart) || missingInARow >= BROWSER_MISSING_MAX
    /** Loading the CA can fail (unreadable key file). That must end in a clear error on Home, not a crash of the service. */
    fun caUsable(load: () -> Unit): Boolean = try { load(); true } catch (e: Exception) { false }
    /** A prepare() that returns an Intent is transient when the ACTIVATE_VPN appop is still granted: the consent is there,
     *  the call just did not bind it yet (a start while the device is still locked, an OEM that answers late). Then the
     *  watchdog keeps retrying, and the user is not told the permission was denied.
     *  [appOpAllowed] false means the user really has not allowed the VPN: only a tap in the app fixes that, so give up. */
    fun consentIsTransient(appOpAllowed: Boolean): Boolean = appOpAllowed
    /** The ACTIVATE_VPN appop answers MODE_ALLOWED only when the user has consented; every other mode, and a
     *  check that throws (a missing AppOps service, a security exception), is "not allowed". Pure so the four
     *  outcomes can be asserted without a device: [mode] is the appop read. */
    fun vpnConsentGranted(mode: () -> Int): Boolean = runCatching { mode() == android.app.AppOpsManager.MODE_ALLOWED }.getOrDefault(false)
    /** Without VPN consent only the user can fix it (open the app): retrying every minute helps nobody. With the appop still
     *  granted it is not the user's consent that is missing, so the watchdog stays armed and the retry continues. */
    fun disarmsWatchdogForConsent(consentMissing: Boolean, appOpAllowed: Boolean = false): Boolean = consentMissing && !appOpAllowed
    /** A proxy thread that is still alive after tearDown belongs to a stopped proxy: a fast Stop then Start must build a new one. */
    fun proxyReusable(threadAlive: Boolean, stopped: Boolean): Boolean = threadAlive && !stopped
    /** tearDown's once-per-run gate opens only for a real start. A second start intent while the tunnel is up must not open it (two teardowns in one run). */
    fun rearmsTearDown(vpnUp: Boolean): Boolean = !vpnUp
    /** Right after establish(): the proxy must be alive, not stopped and not have died, or the tunnel would swallow the browser's traffic. */
    fun proxyUsable(threadAlive: Boolean, stopped: Boolean, died: Boolean): Boolean = threadAlive && !stopped && !died
    enum class Step { NOTHING, OPEN }
    /** What a start intent does: with the tunnel already up it does nothing; otherwise it opens a new run. [vpnUp] is the real state (vpnInterface != null). */
    fun step(vpnUp: Boolean): Step = if (vpnUp) Step.NOTHING else Step.OPEN
    /** A start that came from the watchdog is only valid while the watchdog is armed: the user's Stop may have disarmed it after the alarm fired. A user start (not from the watchdog) is always valid. */
    fun watchdogStartAllowed(fromWatchdog: Boolean, armed: Boolean): Boolean = !fromWatchdog || armed
    /** A null intent is the system restarting a sticky service. After the user's Stop (the watchdog is disarmed) it must not bring the filter back; a start with an intent (the user's Start, Always-on's own intent, the watchdog's) is judged by [watchdogStartAllowed] alone. */
    fun stickyStartAllowed(hasIntent: Boolean, armed: Boolean): Boolean = hasIntent || armed
}

/** What to do after the CA could not be loaded: [n] is the number of failures in a row including this one. The watchdog retries (back-off) up to MAX_RETRIES times, then gives up and says so once. */
internal object CaFailPolicy {
    const val MAX_RETRIES = 6
    class Decision(val disarm: Boolean, val alert: Boolean)
    /** [countable]: only a start from the watchdog counts; a user pressing Start never moves the counter, disarms or alerts. */
    fun onFailure(n: Int, countable: Boolean = true): Decision =
        if (!countable) Decision(disarm = false, alert = false) else Decision(disarm = n > MAX_RETRIES, alert = n == MAX_RETRIES + 1)
}

/** Decisions for a thread that ended: the tunnel and the proxy must stand or fall together. */
internal object RecoverGate {
    /** The tunnel counts as up from establish() on, not only once the tun loop flag is set. */
    fun tunnelUp(vpnInterfaceSet: Boolean, tunRunning: Boolean): Boolean = vpnInterfaceSet || tunRunning
    /** The proxy thread ended: a crash unless we stopped it ourselves. A normal return from startBlocking that nobody asked for is a crash too. */
    fun proxyExitIsCrash(threw: Boolean, stoppedByUs: Boolean): Boolean = threw || !stoppedByUs
}

/** A start that fails while "Block connections without VPN" is on leaves the browser without network. The watchdog path alerts through its own counter; a user start, or a watchdog start that just disarmed itself, gets no retry, so say how to leave lockdown now. */
internal object StartFailPolicy {
    /** A retry is coming only for a start the watchdog made, the boot/update receiver made, or the system made (Always-on, sticky restart), and only while the watchdog is armed. A user start is never retried: it alerts at once. */
    fun lockdownAlert(lockdown: Boolean, fromWatchdog: Boolean, armed: Boolean, fromBoot: Boolean = false, systemStart: Boolean = false): Boolean = lockdown && !((fromWatchdog || fromBoot || systemStart) && armed)
    /** The service could not startForeground (background start limit, FGS type refused): post the "filter stopped" alert now? While the watchdog is armed, and for a system start (Always-on, sticky restart) even when it is not: no screen is open then, and nothing would retry or tell the user. A user start shows the Home error. */
    fun fgsRefusedAlert(armed: Boolean, systemStart: Boolean): Boolean = armed || systemStart
    /** A start cut short because a tearDown on another thread ended the run while it was opening the tunnel (failStart stale): when to try again. [stopRequested] is a Stop or a revoke. */
    fun staleRetryDelayMs(armed: Boolean, fromWatchdog: Boolean, fromBoot: Boolean, stopRequested: Boolean, systemStart: Boolean): Long? =
        retryDelayMs(armed, fromWatchdog, fromBoot, false, stopRequested, systemStart)
    /** After a failed start: when to try again. A watchdog start already has its next tick scheduled by the alarm receiver (null). A boot or update start has none, and neither has an Always-on (system) start: the armed flag is a prefs boolean and an app force-stop clears the alarm, so nothing may be pending. Schedule one, unless a disarm took the watchdog away. */
    fun retryDelayMs(armed: Boolean, fromWatchdog: Boolean, fromBoot: Boolean, noBrowser: Boolean = false, stopRequested: Boolean = false, systemStart: Boolean = false): Long? =
        if (armed && (fromBoot || systemStart) && !fromWatchdog && !stopRequested) (if (noBrowser) maxOf(BOOT_RESTART_MS, 60_000L) else BOOT_RESTART_MS) else null
}

/** Misses in a row that count toward the disarm: one per 5 min at most, so a boot miss and the watchdog tick 20 s later are one miss (Chrome mid-update). */
internal object NoBrowserCount {
    const val MIN_GAP_MS = 300_000L
    /** Whether bumpNoBrowser writes the count and its time after [next] returned [newCount]: when the count changed, and also when the clock went back since the last counted miss (the time moves to the new clock, the count stays), so a clock set back cannot freeze the count. */
    fun shouldStore(prev: Int, newCount: Int, last: Long, nowMs: Long): Boolean = newCount != prev || nowMs < last
    fun next(prev: Int, lastCountedAtMs: Long?, nowMs: Long): Int =
        if (lastCountedAtMs == null || nowMs - lastCountedAtMs >= MIN_GAP_MS) prev + 1 else prev
}
