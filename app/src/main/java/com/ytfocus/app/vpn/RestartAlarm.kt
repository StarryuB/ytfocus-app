package com.ytfocus.app.vpn

/**
 * The watchdog has one alarm (same PendingIntent, the last call wins). A tick that was already dispatched when a restart alarm was set
 * (crash, rebuild, browser change) sees the service still running and would set the 5 minute tick over it. This remembers when the
 * newest alarm is due, so that tick can leave the newer alarm alone.
 */
internal object RestartAlarm {
    /** [dueAt]: SystemClock.elapsedRealtime() at which the alarm just set fires; 0 for none. */
    @Volatile private var due = 0L

    fun set(dueAt: Long) { due = dueAt }

    /** [now]: elapsedRealtime when the executing tick began. True when an alarm due after [now] was set since that tick fired. */
    fun newerPending(now: Long): Boolean = due > now
}
