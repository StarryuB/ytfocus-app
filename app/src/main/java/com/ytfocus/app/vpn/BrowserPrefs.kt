package com.ytfocus.app.vpn

import android.content.Context

/**
 * The browser picker's saved choice. Plain SharedPreferences, not the DataStore the other settings use: the service reads it
 * synchronously on the main thread before startForeground's 10 s budget (the same reason L10n and the watchdog keep theirs
 * there), and the picker writes it from the main thread. Never throws: a damaged value reads as "never chosen".
 */
object BrowserPrefs {
    private const val FILE = "ytfocus_browsers"
    private const val KEY = "enabled"

    fun get(ctx: Context): Set<String>? = try {
        BrowserSelection.decode(SafePrefs.string(ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE), KEY, null))
    } catch (_: Throwable) { null }

    fun set(ctx: Context, chosen: Set<String>) {
        try {
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, BrowserSelection.encode(chosen)).apply()
        } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("browser prefs write", e) }
    }
}
