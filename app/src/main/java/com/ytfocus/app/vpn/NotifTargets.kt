package com.ytfocus.app.vpn

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.mutableStateOf
import com.ytfocus.app.MainActivity

/** What a tap on one of our notifications opens. MainActivity is exported, so only the names below are accepted from an intent extra. */
internal object NotifTargets {
    const val EXTRA_SCREEN = "ytf_screen"
    const val HOME = "home"
    const val CERT = "cert"
    const val STATUS = "status"
    private const val SETUP = "setup"
    /** Extra of the "turn it back on" alerts: a tap runs the same start path as the big button, once. */
    const val EXTRA_ACTION = "ytf_action"
    const val ACTION_START = "start"
    const val START_REQUEST_CODE = 7
    /** Set by MainActivity, taken once by Home. */
    val startRequested = mutableStateOf(false)
    fun takeStartRequest(): Boolean { if (!startRequested.value) return false; startRequested.value = false; return true }
    /** Only the exact start value, only after setup, only while the filter is off. */
    fun launchAction(extra: String?, setupDone: Boolean, running: Boolean): Boolean = extra == ACTION_START && setupDone && !running
    /** NEW_TASK | SINGLE_TOP | CLEAR_TOP: a tap while the app runs reuses that activity (onNewIntent) instead of stacking a second one. */
    const val FLAGS = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP

    /** One request code per screen: FLAG_UPDATE_CURRENT replaces the extras of an existing PendingIntent, so two screens must not share one. */
    fun requestCodeFor(screen: String): Int = when (screen) { CERT -> 5; STATUS -> 6; else -> 0 }

    /** An outside caller controls the extras: a broken bundle makes getStringExtra throw, and that must not crash the app. */
    fun safeExtra(read: () -> String?): String? = runCatching(read).getOrNull()

    fun screenFor(extra: String?, setupDone: Boolean): String = when {
        !setupDone -> SETUP
        extra == CERT || extra == STATUS || extra == HOME -> extra
        else -> HOME
    }

    fun pending(ctx: Context, screen: String, start: Boolean = false): PendingIntent = PendingIntent.getActivity(
        ctx, if (start) START_REQUEST_CODE else requestCodeFor(screen),
        Intent(ctx, MainActivity::class.java).addFlags(FLAGS).putExtra(EXTRA_SCREEN, screen).also { if (start) it.putExtra(EXTRA_ACTION, ACTION_START) },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
