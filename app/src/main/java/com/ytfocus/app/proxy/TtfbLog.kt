package com.ytfocus.app.proxy

/** Phase timings of the proxy (accept, forge, handshake, connect, first upstream byte, body, inject, first client write; rewrite phases dec/proc/inB/outB) to logcat tag YTF-TTFB. A no-op in JVM tests unless [sink] is set. */
object TtfbLog {
    @Volatile internal var sink: ((String) -> Unit)? = null
    fun i(msg: String) { sink?.invoke(msg); com.ytfocus.app.Dbg.i("YTF-TTFB", msg) }
}
