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
    private const val SKIP_NOTIF = "skip_notif"
    private const val SKIP_BATTERY = "skip_battery"
    private const val SKIP_CERT = "skip_cert"
    private const val NOTIF_ASKED = "notif_asked"

    /** A "Not now" the user made. Kept on disk, not only in the activity's saved state: closing the app (Back) or a kill dropped the
        saved state, and the next open asked the same question again (a device that cannot install the CA meets this every time). */
    enum class Skip { NOTIF, BATTERY, CERT }

    fun skipped(ctx: Context, which: Skip): Boolean =
        com.ytfocus.app.vpn.SafePrefs.bool(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), key(which), false)

    fun markSkipped(ctx: Context, which: Skip) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(key(which), true).apply()
    }

    /** Setup finished: the wizard's skips are spent and a later wizard (a replaced CA) starts clean -- except the notification
        one, which becomes "already asked". Dropping it made the Home frame ask the same dialog the user had just refused with
        Not now on step 1, because markSetupDone runs before MainActivity's post-setup ask. */
    fun finishSkips(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val e = p.edit().remove(SKIP_BATTERY).remove(SKIP_CERT)
        if (com.ytfocus.app.vpn.SafePrefs.bool(p, SKIP_NOTIF, false)) e.remove(SKIP_NOTIF).putBoolean(NOTIF_ASKED, true)
        e.apply()
    }

    /** Whether Home may ask for notifications after setup: not after the user skipped the step, and only once per install. */
    fun shouldAskNotifications(skippedNotif: Boolean, asked: Boolean): Boolean = !skippedNotif && !asked

    fun shouldAskNotifications(ctx: Context): Boolean {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return shouldAskNotifications(
            skippedNotif = com.ytfocus.app.vpn.SafePrefs.bool(p, SKIP_NOTIF, false),
            asked = com.ytfocus.app.vpn.SafePrefs.bool(p, NOTIF_ASKED, false)
        )
    }

    fun markNotifAsked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(NOTIF_ASKED, true).apply()
    }

    private fun key(which: Skip) = when (which) {
        Skip.NOTIF -> SKIP_NOTIF
        Skip.BATTERY -> SKIP_BATTERY
        Skip.CERT -> SKIP_CERT
    }

    /** Upgrade path: an installation that already has the CA and has run the filter before counts as set up. */
    fun shouldMigrate(done: Boolean, caInstalled: Boolean, ran: Boolean): Boolean = !done && caInstalled && ran

    /** The filter started at least once, or an older version left the watchdog armed. */
    fun hasRun(ctx: Context): Boolean =
        com.ytfocus.app.vpn.SafePrefs.bool(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), RAN, false) || com.ytfocus.app.vpn.Watchdog.isArmed(ctx)

    fun markVpnRan(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(RAN, true).commit() }
}
