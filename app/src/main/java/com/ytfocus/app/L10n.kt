package com.ytfocus.app

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/* Per-app language override. Stored in plain SharedPreferences so
   attachBaseContext can read it synchronously. Default: English, whatever the device language is (the owner, 2026-11-30 18:54
   "doi giao dien sang tieng anh"); Vietnamese is a choice on the Settings page, not the default. */
object L10n {
    private const val PREFS = "ytfocus_lang"
    private const val KEY = "lang"

    /** The languages the app has resources for (Languages.all). Anything stored that is not one of them (damaged file, another build) reads as the fallback. */
    internal fun supported(lang: String?): String = Languages.byTag(lang).tag

    /** Runs in attachBaseContext: it must never throw (a value of another type under "lang" is a ClassCastException from getString). */
    fun current(ctx: Context): String = try {
        val stored = com.ytfocus.app.vpn.SafePrefs.string(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE), KEY, null)
        if (stored == null) defaultFor(Locale.getDefault()) else supported(stored)
    } catch (_: Throwable) { defaultFor(Locale.getDefault()) }

    /** Nothing chosen yet: the fallback language (English). The device language no longer decides the UI (it used to: a Vietnamese device read "vi"). */
    @Suppress("UNUSED_PARAMETER")
    fun defaultFor(locale: Locale?): String = Languages.fallback.tag

    fun set(ctx: Context, lang: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, supported(lang)).commit()
    }

    fun wrap(ctx: Context): ContextWrapper {
        val locale = Locale.forLanguageTag(current(ctx))
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return ContextWrapper(ctx.createConfigurationContext(config))
    }
}
