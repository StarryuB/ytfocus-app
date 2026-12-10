package com.ytfocus.app.proxy

import java.net.Socket

internal const val PLAIN_READ_TIMEOUT_MS = 30_000
/** A write of the answer to a browser that stopped reading has no socket timeout: after this long the stall guard closes the client. Same patience as the origin read. */
internal const val PLAIN_WRITE_STALL_MS = 30_000L

/** The origin a plain request goes to. Null (the connection is closed) when the request names two authorities:
 *  two Host lines that disagree, or an absolute-URI whose host is not the Host header's (RFC 9110 5.4: a server must
 *  answer 400 to a request whose Host fields conflict; 3.2.2: the absolute-URI, not the Host header, would rule at
 *  the origin). Connecting by one authority and forwarding both would let the origin serve the other's content over
 *  this connection. With no Host line the absolute-URI's host is used (this is a proxy: that is where such requests point). */
/** Host and port of an authority string: brackets for v6, port absent or empty means 80, a port outside
    1..65535 or an empty host refuses the whole authority (null). */
internal fun splitHostPort(authority: String): Pair<String, Int>? {
    val a = authority.trim()
    if (a.startsWith("[")) {
        val end = a.indexOf(']'); if (end < 0) return null
        val rest = a.substring(end + 1)
        val port = if (rest.isEmpty()) 80 else if (rest.startsWith(":")) rest.substring(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null else return null
        return a.substring(1, end) to port
    }
    val port = a.substringAfter(':', "").let { if (it.isEmpty()) 80 else it.toIntOrNull()?.takeIf { p -> p in 1..65535 } ?: return null }
    val host = a.substringBefore(':')
    return if (host.isEmpty()) null else host to port
}

internal fun plainTarget(reqLine: String, headers: List<String>): Pair<String, Int>? {
    fun norm(hp: Pair<String, Int>): Pair<String, Int> = hp.first.lowercase(java.util.Locale.ROOT).trimEnd('.') to hp.second   /* case and a trailing dot do not make another authority */
    val hosts = headers.filter { it.substringBefore(':').trim().equals("host", true) }
        .mapNotNull { splitHostPort(it.substringAfter(':')) }
    if (hosts.size != headers.count { it.substringBefore(':').trim().equals("host", true) }) return null   /* a Host line that does not parse is not guessed at */
    if (hosts.map(::norm).distinct().size > 1) return null
    var target = hosts.firstOrNull()
    val abs = reqLine.substringAfter(' ').substringBefore(' ')
    if (abs.startsWith("http://", true)) {
        val u = splitHostPort(abs.substringAfter("://").substringBefore('/').substringBefore('?')) ?: return null
        if (target != null && norm(target!!) != norm(u)) return null
        target = u
    }
    return target
}
/** Relays one plain-HTTP request to its origin and copies the answer back, then closes. YouTube is HTTPS; this is a fallback. */
internal fun relayPlainOnce(client: Socket, head: String, connect: (String, Int) -> Socket, readTimeoutMs: Int = PLAIN_READ_TIMEOUT_MS, stallMs: Long = PLAIN_WRITE_STALL_MS) {
    val lines = head.split("\r\n")
    val reqLine = lines.firstOrNull() ?: return
    if (reqLine.isEmpty()) return
    val headers = lines.drop(1).filter { it.isNotEmpty() }
    val (thost, tport) = plainTarget(reqLine, headers) ?: return
    connect(thost, tport).use { u ->
        u.soTimeout = readTimeoutMs
        val out = u.outputStream
        out.write(plainRequestBytes(reqLine, headers))
        out.flush()
        var total = 0L
        /* a browser that stops reading would block the answer write for ever (a Socket write has no timeout): the watchdog closes the client, same pattern as Tunnel and MitmSession */
        val guard = StallGuardOut(client.outputStream, stallMs) { try { client.close() } catch (_: Exception) {} }
        Watch.add(guard)
        try {
            val buf = ByteArray(8192); val inp = u.inputStream
            while (true) { val n = inp.read(buf); if (n < 0) break; guard.write(buf, 0, n); total += n }
        } catch (_: java.net.SocketTimeoutException) {
            if (total == 0L) {
                /* silent origin before any byte: a clean error page, not an empty answer */
                runCatching { client.outputStream.write("HTTP/1.1 504 Gateway Timeout\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray()); client.outputStream.flush() }
            } else {
                /* the answer was cut: a plain close would read as a complete close-delimited body. Reset, so the browser shows an error. */
                runCatching { client.setSoLinger(true, 0) }
                runCatching { client.close() }
            }
        } finally { Watch.remove(guard) }
    }
}
