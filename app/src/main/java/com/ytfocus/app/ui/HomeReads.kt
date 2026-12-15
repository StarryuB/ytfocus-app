package com.ytfocus.app.ui

import android.content.Context
import com.ytfocus.app.vpn.AlwaysOn
import com.ytfocus.app.vpn.PrivateDns
import com.ytfocus.app.vpn.PrivateDnsMode

/**
 * What Home and Status show from system state. [read] does the prefs, Settings and PackageManager work and must run on Dispatchers.IO
 * (at resume); the first frame of a screen starts from [last], the previous result, so nothing is read on Main and nothing flickers.
 */
internal object HomeReads {
    data class Snapshot(
        val alwaysOn: AlwaysOn.Status = AlwaysOn.Status(false, false),
        val dns: PrivateDnsMode = PrivateDnsMode.OPPORTUNISTIC,
        val armed: Boolean = false,
        val down: Int = 0,
        val notifOn: Boolean = true,
        val filtersBad: Boolean = false,
        val bgRestricted: Boolean = false,
        val restrictBg: Int = 1,
        /** How many installed browsers the filter covers (the Browsers row's value): a PackageManager read, so never on Main. */
        val browsers: Int = 0)

    @Volatile var last = Snapshot()
    private val gen = java.util.concurrent.atomic.AtomicInteger()
    /** One per resume: a result is used only while its generation is still the latest. */
    fun begin(): Int = gen.incrementAndGet()
    fun isCurrent(g: Int): Boolean = readIsCurrent(g, gen.get())
    /** Caches [s] and returns it when [g] is current, else null (a slower older read must not overwrite a newer one). */
    @Synchronized fun publish(g: Int, s: Snapshot): Snapshot? = if (isCurrent(g)) { last = s; s } else null

    /** The state that changes while a screen stays open (a Stop, a failed restart, the notification switch pulled from the shade): prefs and one binder call, run on Dispatchers.IO. */
    data class Light(val alwaysOn: AlwaysOn.Status, val armed: Boolean, val down: Int, val notifOn: Boolean, val browsers: Int)
    const val LIGHT_POLL_MS = 5_000L
    internal fun lightRead(ctx: Context, running: Boolean): Light = Light(
        alwaysOn = AlwaysOn.status(ctx, ctx.packageName, running),
        armed = com.ytfocus.app.vpn.Watchdog.isArmed(ctx),
        down = com.ytfocus.app.vpn.Watchdog.consecutiveDown(ctx),
        notifOn = runCatching { com.ytfocus.app.vpn.NotifNote.enabled(ctx) }.getOrDefault(true),
        browsers = browserCount(ctx))
    /** [lightRead] and cache it for the first frame of the next screen. */
    fun light(ctx: Context, running: Boolean): Light = lightRead(ctx, running).also { l ->
        synchronized(this) { last = last.copy(alwaysOn = l.alwaysOn, armed = l.armed, down = l.down, notifOn = l.notifOn, browsers = l.browsers) }
    }

    suspend fun filtersNow(ctx: Context): Boolean = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { filtersProblem(ctx) }

    /** Null when a newer resume started meanwhile. Run on Dispatchers.IO. */
    fun read(ctx: Context, running: Boolean, g: Int): Snapshot? {
        val l = lightRead(ctx, running)
        val s = Snapshot(
            alwaysOn = l.alwaysOn,
            dns = PrivateDns.read(ctx),
            armed = l.armed,
            down = l.down,
            notifOn = l.notifOn,
            filtersBad = filtersProblem(ctx),
            bgRestricted = runCatching { (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isBackgroundRestricted }.getOrDefault(false),
            restrictBg = runCatching { (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).restrictBackgroundStatus }.getOrDefault(1),
            browsers = l.browsers)
        return publish(g, s)
    }
}

internal fun readIsCurrent(generation: Int, latest: Int): Boolean = generation == latest

/** The browsers the running filter should cover, from the picker's stored choice among the installed ones. */
internal fun browserCount(ctx: Context): Int =
    com.ytfocus.app.vpn.BrowserSelection.effective(com.ytfocus.app.vpn.BrowserPrefs.get(ctx), com.ytfocus.app.vpn.Browsers.installed(ctx.packageManager)).size
