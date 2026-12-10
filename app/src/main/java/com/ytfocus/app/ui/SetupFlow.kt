package com.ytfocus.app.ui

import android.content.Context

/** Pure decision logic of the setup wizard, kept out of Compose so it can be unit tested. */
object SetupFlow {
    /* Three screens, one button each: 1 = both permissions on one screen (notifications, then the battery exemption),
       2 = certificate, 3 = VPN. The filter starting marks setup done and closes the wizard, so the Finish screen is gone. */
    const val NOTIF = 1
    const val CERT = 2
    const val VPN = 3
    const val DONE = 4

    /** Number of steps shown in the progress bar (DONE is not a step: the wizard closes itself there). */
    const val STEPS = 3

    fun stepFor(
        notif: Boolean, cert: Boolean, running: Boolean, battery: Boolean, skippedBattery: Boolean,
        skippedNotif: Boolean = false, skippedCert: Boolean = false
    ): Int = when {
        /* screen 1 holds both permissions: it stays until notifications are granted (or skipped) and the battery is unrestricted (or skipped) */
        (!notif && !skippedNotif) || (!battery && !skippedBattery) -> NOTIF
        !cert && !skippedCert -> CERT
        !running -> VPN
        else -> DONE
    }

    private const val PREFS = "ytf_setup"
    private const val RAN = "ran"

    /** Upgrade path: an installation that already has the CA and has run the filter before counts as set up. */
    fun shouldMigrate(done: Boolean, caInstalled: Boolean, ran: Boolean): Boolean = !done && caInstalled && ran

    /** The filter started at least once, or an older version left the watchdog armed. */
    fun hasRun(ctx: Context): Boolean =
        com.ytfocus.app.vpn.SafePrefs.bool(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), RAN, false) || com.ytfocus.app.vpn.Watchdog.isArmed(ctx)

    fun markVpnRan(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(RAN, true).commit() }
}
