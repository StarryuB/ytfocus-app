package com.ytfocus.app.proxy

/* Counts failed TLS handshakes per host. When the browser keeps rejecting our certificate
   (user removed the CA, or never trusted it), stop intercepting that host for a while so the
   page loads unfiltered. Fail-open, same as pressing Stop. */
class MitmFailPolicy(
    private val threshold: Int = 3,
    private val windowMs: Long = 5 * 60_000,
    private val tunnelMs: Long = 5 * 60_000,
    /** Hosts remembered in each table. The host is any name under youtube.com that reaches the proxy; the oldest entry goes first. */
    private val maxHosts: Int = 256,
) {
    private val fails = object : LinkedHashMap<String, ArrayDeque<Long>>(16, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArrayDeque<Long>>?) = size > maxHosts
    }
    /** Trips since the last good handshake (or clear): a CA that stays untrusted pauses for longer each time instead of breaking 3 loads every 10 min. */
    private val trips = object : LinkedHashMap<String, Int>(16, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?) = size > maxHosts
    }
    private val until = object : LinkedHashMap<String, Long>(16, 0.75f, false) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?) = size > maxHosts
    }

    @Synchronized fun shouldTunnel(host: String, nowMs: Long): Boolean {
        val u = until[host] ?: return false
        if (nowMs >= u) { until.remove(host); fails.remove(host); return false }
        return true
    }

    @Synchronized fun recordHandshakeFailure(host: String, nowMs: Long): Boolean {
        if (shouldTunnel(host, nowMs)) return false
        val q = fails.getOrPut(host) { ArrayDeque() }
        q.addLast(nowMs)
        while (q.isNotEmpty() && nowMs - q.first() > windowMs) q.removeFirst()
        if (q.size >= threshold) {
            val n = (trips[host] ?: 0)
            trips[host] = n + 1
            until[host] = nowMs + minOf(tunnelMs shl minOf(n, 4), 12 * tunnelMs)   /* 5, 10, 20, 40, 60 min */
            q.clear()
            return true
        }
        return false
    }

    /** The user installed the CA: end every pause and forget the failures now. */
    @Synchronized fun clear() { until.clear(); fails.clear(); trips.clear() }

    @Synchronized fun recordHandshakeSuccess(host: String) { fails.remove(host); trips.remove(host) }

    @Synchronized fun tunnelledHosts(nowMs: Long): List<String> =
        until.filter { it.value > nowMs }.keys.sorted()
}
