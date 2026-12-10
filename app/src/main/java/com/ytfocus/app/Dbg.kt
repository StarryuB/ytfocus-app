package com.ytfocus.app

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log

/** Logcat lines that name a host, SNI, IP or browser package. Written only when the app is debuggable; a release build logs none of them. */
object Dbg {
    @Volatile var on = false
    fun init(ctx: Context) { on = (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 }
    fun i(tag: String, m: String) { if (on) try { Log.i(tag, m) } catch (_: Throwable) {} }   // Log is absent in JVM tests
    fun w(tag: String, m: String) { if (on) try { Log.w(tag, m) } catch (_: Throwable) {} }
    fun d(tag: String, m: String) { if (on) try { Log.d(tag, m) } catch (_: Throwable) {} }
}
