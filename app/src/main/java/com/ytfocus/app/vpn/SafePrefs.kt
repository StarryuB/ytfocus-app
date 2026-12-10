package com.ytfocus.app.vpn

import android.content.SharedPreferences

/** SharedPreferences reads that never throw: a value of another type under the key (damaged file, another build) is a ClassCastException from getBoolean/getInt, and these run in receivers and the service. It reads as the default and the next write replaces it. */
internal object SafePrefs {
    fun bool(p: SharedPreferences, key: String, def: Boolean): Boolean =
        try { p.getBoolean(key, def) } catch (e: ClassCastException) { com.ytfocus.app.proxy.SwallowLog.w("prefs $key", e); def }
    fun long(p: SharedPreferences, key: String, def: Long): Long =
        try { p.getLong(key, def) } catch (e: ClassCastException) { com.ytfocus.app.proxy.SwallowLog.w("prefs $key", e); def }
    fun string(p: SharedPreferences, key: String, def: String?): String? =
        try { p.getString(key, def) } catch (e: ClassCastException) { com.ytfocus.app.proxy.SwallowLog.w("prefs $key", e); def }
    fun int(p: SharedPreferences, key: String, def: Int): Int =
        try { p.getInt(key, def) } catch (e: ClassCastException) { com.ytfocus.app.proxy.SwallowLog.w("prefs $key", e); def }
}
