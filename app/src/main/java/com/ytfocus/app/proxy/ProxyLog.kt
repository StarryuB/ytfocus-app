package com.ytfocus.app.proxy

/** Proxy messages (they can name a host or carry an exception message). Written to logcat only through Dbg, so a release build logs none of them. [sink] is the test seam. */
internal object ProxyLog {
    @Volatile internal var sink: ((String) -> Unit)? = null
    fun w(msg: String) { sink?.invoke(msg); com.ytfocus.app.Dbg.w("YTF-PROXY", msg) }
    fun i(msg: String) { sink?.invoke(msg); com.ytfocus.app.Dbg.i("YTF-PROXY", msg) }
    fun d(msg: String) { sink?.invoke(msg); com.ytfocus.app.Dbg.d("YTF-PROXY", msg) }
}
