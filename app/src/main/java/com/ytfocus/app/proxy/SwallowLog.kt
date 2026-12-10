package com.ytfocus.app.proxy

import java.util.concurrent.atomic.AtomicInteger

/** Records an exception that was deliberately not rethrown: logcat YTF-SWALLOW plus a counter. Logcat is a no-op in JVM tests. */
object SwallowLog {
    private val n = AtomicInteger()
    fun w(where: String, e: Throwable) {
        n.incrementAndGet()
        com.ytfocus.app.Dbg.w("YTF-SWALLOW", "$where: $e")
    }
    fun count(): Int = n.get()
}
