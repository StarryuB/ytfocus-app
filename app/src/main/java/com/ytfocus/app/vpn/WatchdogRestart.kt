package com.ytfocus.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ytfocus.app.L10n
import com.ytfocus.app.R

/** The watchdog's restart of the service. When the system refuses it (foreground start from an inexact alarm, background limits), the filter stays off: the user must be told. */
internal object WatchdogRestart {
    fun attempt(start: () -> Unit, alert: () -> Unit, flag: EpisodeFlag = MemoryFlag()): Boolean = try { start(); true } catch (e: Exception) {
        if (!flag.shown) runCatching(alert).onSuccess { flag.shown = true }   /* once per down episode; a failed alert is tried again */
        false
    }
    /** No alarm could be set (not even the inexact one): the watchdog is dead until the next start. Same once-per-episode alert as a refused restart. Returns true when [kind] is NONE. */
    fun noAlarm(alert: () -> Unit, flag: EpisodeFlag, kind: AlarmKind = AlarmKind.NONE, clear: () -> Unit = {}): Boolean {
        if (kind != AlarmKind.NONE) {
            /* an alarm can be set again: the warning is over */
            if (flag.shown) { flag.shown = false; runCatching(clear) }
            return false
        }
        attempt({ throw IllegalStateException("watchdog has no next alarm") }, alert, flag)
        return true
    }
    /** True when the watchdog posted the alert in this down episode; the flag is spent. Only then may a successful start remove the alert. */
    /** The watchdog tick found the service running: the down episode is over, so the watchdog's own alert (if it posted one) goes away now. */
    fun onTickRunning(flag: EpisodeFlag, clear: () -> Unit) { if (takeShown(flag)) clear() }
    /** The system refused startForeground for a restart: the service stops itself at once, so the start call did not throw and attempt() never saw it. Same once-per-episode alert. */
    fun fgsRefused(alert: () -> Unit, flag: EpisodeFlag) { attempt({ throw IllegalStateException("startForeground refused") }, alert, flag) }
    /** The IPv6-only notice, once per episode: posted at the first start on a network without IPv4, not again at every restart there (a dismissed notice stays dismissed); a start on a network with IPv4 clears it and ends the episode. A failed post is tried again at the next start. */
    fun ipv6Notice(dualStack: Boolean, flag: EpisodeFlag, show: () -> Unit, clear: () -> Unit) {
        if (dualStack) { flag.shown = false; runCatching(clear) }
        else if (!flag.shown) runCatching(show).onSuccess { flag.shown = true }
    }
    /** The CA could not be read for the last time: tell the user once. The flag is set only when the alert really went out. */
    fun caFailedAlert(alert: () -> Unit, flag: EpisodeFlag) { attempt({ throw IllegalStateException("CA unreadable") }, alert, flag) }
    /** The lockdown notice (id 5): once per down episode, like the other watchdog notices, so a notice the user dismissed does not come back every tick. The flag is set only when the post really went out, so a failed post is tried again. [force]: a start the user pressed or a revoke reports every time (and still marks the episode, so the next tick stays quiet). The episode ends with a running tick or a Stop. */
    fun lockdownStuck(alert: () -> Unit, flag: EpisodeFlag, force: Boolean = false) {
        if (force || !flag.shown) runCatching(alert).onSuccess { flag.shown = true }
    }
    fun takeShown(flag: EpisodeFlag): Boolean { val v = flag.shown; flag.shown = false; return v }
}

/** "The alert was already shown in this down episode". Cleared when the episode ends (the service runs again). */
interface EpisodeFlag { var shown: Boolean }
class MemoryFlag : EpisodeFlag { override var shown = false }

/** The "filter stopped" alert (same text, channel and id 2 as the service's own), for code that runs without the service. One notification: a repeat replaces it and does not sound again. */
internal object StopAlert {
    private const val ALERT_CHANNEL_ID = NotifChannels.ALERTS
    const val ID = 2
    /** The "VPN permission reset" alert posted by the service. */
    const val CONSENT_ID = 3
    /** A running filter makes the "stopped" and "consent" alerts stale. */
    fun alertsToClear(started: Boolean): List<Int> = if (started) listOf(ID, CONSENT_ID) else emptyList()
    /** The one-line text is cut on a narrow shade: any alert with text uses the expanded style. */
    fun alertNeedsBig(text: String): Boolean = text.isNotEmpty()
    fun show(ctx: Context) = post(ctx, ID, R.string.alert_stopped_title, R.string.alert_stopped_text, start = true)
    /** The CA could not be read six times in a row: same alert, the existing ca_failed text. */
    fun showCaFailed(ctx: Context) = post(ctx, ID, R.string.alert_stopped_title, R.string.ca_failed, NotifTargets.CERT)
    /** The filter runs but no restart alarm could be set: its own notification (id 4, own text), it stays until an alarm can be set again or the user stops the filter. */
    const val NOALARM_ID = 4
    /** Lockdown is on and the filter keeps failing to start: id 5, tap opens the system VPN settings where the block can be turned off. */
    const val LOCKDOWN_ID = 5
    fun showLockdownStuck(ctx: Context) = post(ctx, LOCKDOWN_ID, R.string.alert_lockdown_title, R.string.alert_lockdown_text,
        target = Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    fun clearLockdownStuck(ctx: Context) { runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(LOCKDOWN_ID) } }
    fun showNoAlarm(ctx: Context) = post(ctx, NOALARM_ID, R.string.alert_noalarm_title, R.string.alert_noalarm_text, info = true)
    fun clearNoAlarm(ctx: Context) { runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NOALARM_ID) } }

    /** No usable browser and the watchdog gave up: its own short title and body (the long browser_missing line on Home puts the outcome last, where a collapsed notification cuts it), tap opens Home (which offers the browser). */
    const val BROWSER_MISSING_ID = 6
    fun showBrowserMissing(ctx: Context) = post(ctx, BROWSER_MISSING_ID, R.string.alert_browser_title, R.string.alert_browser_text, start = true)
    fun clearBrowserMissing(ctx: Context) { runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(BROWSER_MISSING_ID) } }
    /** The network has no IPv4 at all (not even a clat link): the tun is IPv4-only and YouTube names get no AAAA, so YouTube fails closed. Info channel, own text. */
    const val IPV6_ONLY_ID = 7
    fun showIpv6Only(ctx: Context) = post(ctx, IPV6_ONLY_ID, R.string.alert_ipv6_title, R.string.alert_ipv6_text, info = true)
    fun clearIpv6Only(ctx: Context) { runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(IPV6_ONLY_ID) } }
    /** A new CA replaced the old one (expired, rejected or damaged) and may have been made with nobody in the app: the browser does not trust it yet, so YouTube is not filtered. Id 8, tap opens the Certificate page. */
    const val CA_REPLACED_ID = 8
    fun showCaReplaced(ctx: Context) = post(ctx, CA_REPLACED_ID, R.string.vpn_cert_needed, R.string.home_cert_paused, NotifTargets.CERT)
    /** The store holds the current CA: the notice is stale. Cancelling a notice that is not there does nothing. */
    fun clearCaReplaced(ctx: Context) { runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(CA_REPLACED_ID) } }

    private fun post(ctx: Context, id: Int, titleRes: Int, textRes: Int, screen: String = NotifTargets.HOME, info: Boolean = false, target: Intent? = null, start: Boolean = false) {
        val c = L10n.wrap(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = if (info) NotifChannels.INFO else ALERT_CHANNEL_ID
        nm.createNotificationChannel(if (info) NotificationChannel(channel, c.getString(R.string.notif_channel_info), NotifChannels.INFO_IMPORTANCE).apply { description = c.getString(R.string.notif_channel_info_desc) } else NotificationChannel(channel, c.getString(R.string.notif_channel_alerts), NotifChannels.ALERTS_IMPORTANCE).apply { description = c.getString(R.string.notif_channel_alerts_desc) })
        val openApp = if (target != null) PendingIntent.getActivity(ctx, id, target, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) else NotifTargets.pending(ctx, screen, start)
        nm.notify(id, Notification.Builder(ctx, channel)
            .setContentTitle(c.getString(titleRes))
            .setContentText(c.getString(textRes))
            .setSmallIcon(R.drawable.ic_stat)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .also { b -> val t = c.getString(textRes); if (alertNeedsBig(t)) b.setStyle(Notification.BigTextStyle().bigText(t)) }
            .build())
    }
    fun clear(ctx: Context) { runCatching { val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager; for (id in alertsToClear(started = true)) nm.cancel(id) } }
}
