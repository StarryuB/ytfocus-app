package com.ytfocus.app.vpn

/** Home line shown while the filter runs but the system hides our notifications (no "filter stopped" alert, no Stop button). */
internal object NotifNote {
    fun show(enabled: Boolean, running: Boolean): Boolean = running && !enabled

    /** Notifications reach the user: the system switch is on (off also when Android 13 has no POST_NOTIFICATIONS) AND the ALERTS channel is not blocked (importance NONE = 0; null = not created yet).
     *  The running channel is not read: blocking it does not hide the "filter stopped" alert, so [runningImportance] is ignored. */
    @Suppress("UNUSED_PARAMETER")
    fun enabled(appEnabled: Boolean, alertsImportance: Int?, runningImportance: Int?): Boolean =
        appEnabled && alertsImportance != 0

    fun enabled(ctx: android.content.Context): Boolean = runCatching {
        val nm = ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        enabled(nm.areNotificationsEnabled(), nm.getNotificationChannel(NotifChannels.ALERTS)?.importance, null)
    }.getOrDefault(true)
}
