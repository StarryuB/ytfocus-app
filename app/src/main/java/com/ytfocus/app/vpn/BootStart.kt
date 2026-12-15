package com.ytfocus.app.vpn

/* The first start after a reboot or an app update, and the alarm that covers a start the system kills before
   startForeground. Kept out of Watchdog.kt so the two receivers' shape can be tested on the JVM (BootArmTest). */
internal object BootStart {
    /** Start now; on any refusal use [fallback] (the alarm). Never throws: a receiver that throws is killed with the process work lost. */
    fun run(armed: Boolean, start: () -> Unit, fallback: () -> Unit) {
        if (!armed) return
        try { start() } catch (_: Exception) { try { fallback() } catch (_: Exception) { } }
    }
    /** The fallback alarm is set BEFORE the start: a start whose process dies before startForeground never reaches the
     *  catch in [run] (the system kills it with ForegroundServiceDidNotStartInTimeException) and used to leave no alarm
     *  at all, so the filter stayed off until the app was opened (RESTART_PATHS.md row 7). A start that works replaces
     *  the alarm with the running tick (arm). A pre-arm that throws (no alarm can be set) must not stop the start: the
     *  filter is still better on than off, and Watchdog.schedule already reports the missing alarm (alert id 4). */
    fun preArm(armed: Boolean, arm: () -> Unit) {
        if (!armed) return
        try { arm() } catch (_: Exception) { }
    }
}
