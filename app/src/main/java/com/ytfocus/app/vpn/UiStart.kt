package com.ytfocus.app.vpn

/** The Home screen starts or stops the service from a click handler. On Android 11 (minSdk 30) startService can throw when the app has just gone to the background, and from Android 12 startForegroundService throws
 *  ForegroundServiceStartNotAllowedException in the same moment. An exception in a click handler ends the process, and the VPN service lives in it. [call] turns a refusal into [onRefused]. */
internal object UiStart {
    /** True when [start] went through. Any Exception is a refusal; an Error is not ours to swallow. */
    fun call(start: () -> Unit, onRefused: (Exception) -> Unit): Boolean = try { start(); true } catch (e: Exception) {
        com.ytfocus.app.proxy.SwallowLog.w("ui start refused", e)
        runCatching { onRefused(e) }
        false
    }
}
