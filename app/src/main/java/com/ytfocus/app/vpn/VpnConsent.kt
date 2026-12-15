package com.ytfocus.app.vpn

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import android.os.Process

/* Reads the app-op behind VpnService.prepare() without a screen, a service start or a notification:
   the watchdog probe has to know whether a start can work at all before it spends one.

   Null when this build will not tell us (an unknown op, a vendor AppOpsManager that throws, a context
   without the service): the caller then falls back to prepare() inside the service, which is what the
   app did before this check existed. */
internal object VpnConsent {
    /** AppOpsManager mode for android:activate_vpn, or null when it cannot be read. */
    fun mode(ctx: Context): Int? {
        return try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return null
            val op = AppOpsManager.OPSTR_ACTIVATE_VPN
            val uid = Process.myUid()
            if (Build.VERSION.SDK_INT >= 29) ops.unsafeCheckOpNoThrow(op, uid, ctx.packageName)
            else @Suppress("DEPRECATION") ops.checkOpNoThrow(op, uid, ctx.packageName)
        } catch (e: Exception) {
            com.ytfocus.app.proxy.SwallowLog.w("VpnConsent.mode", e)
            null
        }
    }
}
