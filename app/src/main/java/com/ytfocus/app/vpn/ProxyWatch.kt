package com.ytfocus.app.vpn

import java.util.concurrent.atomic.AtomicInteger

/**
 * Counts flows whose first bytes are an HTTP "CONNECT <youtube name>:port" request: the browser is using a system or Wi-Fi HTTP proxy,
 * so the bridge sees no ClientHello (no SNI) and sends the flow straight on, unfiltered. Observe only: never blocks.
 */
object ProxyWatch {
    private val hits = AtomicInteger(0)
    val count: Int get() = hits.get()

    /** @return true when [first] starts a CONNECT to a YouTube name. */
    fun observe(first: ByteArray): Boolean {
        if (first.size < 10) return false
        val head = String(first, 0, minOf(first.size, 256), Charsets.ISO_8859_1)
        if (!head.startsWith("CONNECT ")) return false
        val end = head.indexOf(' ', 8)
        if (end < 0) return false
        val host = head.substring(8, end).substringBeforeLast(':')
        if (!YtIpSet.isYtName(host)) return false
        hits.incrementAndGet()
        return true
    }

    internal fun reset() { hits.set(0) }
}
