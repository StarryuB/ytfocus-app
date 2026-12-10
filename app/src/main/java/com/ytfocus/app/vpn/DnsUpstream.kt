package com.ytfocus.app.vpn

/* Upstream DNS with fallback. Some networks block 8.8.8.8 (or a route to it dies after a
   Wi-Fi/4G switch); with one fixed server every lookup then times out and nothing loads.
   The server that last answered is tried first, so a dead one costs a timeout once, not
   on every query. send() returns the reply, or null/throws when that server did not answer. */
class DnsUpstream(
    private val servers: List<String>,
    private val systemServers: () -> List<String> = { emptyList() },
    private val totalMs: Long = 3000,
    private val perServerMs: Int = 1000,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    @Volatile private var preferred = 0

    fun reset() { preferred = 0 }

    fun resolve(query: ByteArray, send: (String, ByteArray) -> ByteArray?): ByteArray? {
        val start = preferred
        var failure: ByteArray? = null   /* SERVFAIL/REFUSED: kept only if nobody does better */
        for (k in servers.indices) {
            val i = (start + k) % servers.size
            val r = try { send(servers[i], query) } catch (_: Exception) { null }
            if (r != null && DnsUtil.isServerFailure(r)) { if (failure == null) failure = r; continue }
            if (r != null) { preferred = i; return r }
        }
        /* both fixed servers failed: ask the network's own resolvers (carrier, Wi-Fi) before giving up */
        for (s in systemServers()) {
            if (s in servers) continue
            val r = try { send(s, query) } catch (_: Exception) { null }
            if (r != null && DnsUtil.isServerFailure(r)) { if (failure == null) failure = r; continue }
            if (r != null) return r
        }
        return failure
    }

    /** Like [resolve], but the whole lookup is bounded: each server gets at most perServerMs and the sum never passes totalMs.
     *  [send] receives the timeout it may wait. */
    fun resolveTimed(query: ByteArray, send: (String, ByteArray, Int) -> ByteArray?): ByteArray? {
        val t0 = clock()
        fun left(): Long = totalMs - (clock() - t0)
        fun ask(s: String): ByteArray? {
            val l = left()
            if (l <= 0) return null
            return try { send(s, query, minOf(perServerMs.toLong(), l).toInt()) } catch (_: Exception) { null }
        }
        val start = preferred
        var failure: ByteArray? = null
        for (k in servers.indices) {
            if (left() <= 0) return failure
            val i = (start + k) % servers.size
            val r = ask(servers[i])
            if (r != null && DnsUtil.isServerFailure(r)) { if (failure == null) failure = r; continue }
            if (r != null) { preferred = i; return r }
        }
        for (s in systemServers()) {
            if (s in servers) continue
            if (left() <= 0) return failure
            val r = ask(s)
            if (r != null && DnsUtil.isServerFailure(r)) { if (failure == null) failure = r; continue }
            if (r != null) return r
        }
        return failure
    }

    companion object {
        fun resolve(query: ByteArray, servers: List<String>, send: (String, ByteArray) -> ByteArray?): ByteArray? =
            DnsUpstream(servers).resolve(query, send)
    }
}
