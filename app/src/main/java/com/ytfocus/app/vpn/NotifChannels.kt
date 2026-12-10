package com.ytfocus.app.vpn

import android.app.NotificationManager
import android.content.Context

/** Channel ids. A channel's importance cannot be raised once it exists, so the alerts moved to a new id (HIGH) and the old one is deleted at start. */
internal object NotifChannels {
    const val ALERTS = "ytfocus_alert2"
    const val LEGACY_ALERTS = "ytfocus_alert"
    /** NotificationManager.IMPORTANCE_HIGH: "the filter stopped and YouTube is unfiltered" must pop up. */
    const val ALERTS_IMPORTANCE = NotificationManager.IMPORTANCE_HIGH
    /** Notices that are not "the filter stopped" ("Auto-restart is off", "turn YTFocus back on"): DEFAULT, no heads-up. */
    const val INFO = "ytfocus_info"
    const val INFO_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT

    /** Only the old alert channel; never the new one or the running channel. */
    fun staleIds(existing: Collection<String>): List<String> = existing.filter { it == LEGACY_ALERTS }

    fun migrate(ctx: Context) {
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            for (id in staleIds(nm.notificationChannels.map { it.id })) nm.deleteNotificationChannel(id)
        }
    }
}
