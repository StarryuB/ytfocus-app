package com.ytfocus.app.proxy

import android.net.VpnService
import com.ytfocus.app.inject.FilterConfig
import com.ytfocus.app.inject.PageInjector
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** CONNECT authority -> (host, port). Handles "[v6]:port", "host:port", "host"; port defaults to 443. */
internal fun parseAuthority(authority: String): Pair<String, Int> {
    val (h, p) = parseAuthorityRaw(authority)
    return Pair(if (validAuthorityHost(h, authority.trim().startsWith("["))) h else "", p)
}

/** Plain ASCII host name (letters, digits, '.', '-', '_') or IPv6 literal digits; at most 253 characters. Anything else is refused (empty host: the connection is closed). */
internal fun validAuthorityHost(h: String, v6: Boolean): Boolean =
    h.isEmpty() || (h.length <= 253 && h.all { c -> if (v6) (c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' || c == ':' || c == '.') else (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '-' || c == '_') })

private fun parseAuthorityRaw(authority: String): Pair<String, Int> {
    val a = authority.trim()
    /* port: absent or empty means 443; present it must be 1..65535 in ASCII digits, else the whole authority is refused (empty host) */
    fun port(t: String): Int? = if (t.isEmpty()) 443 else if (t.length <= 5 && t.all { it in '0'..'9' }) t.toInt().takeIf { it in 1..65535 } else null
    if (a.startsWith("[")) {
        val end = a.indexOf(']')
        if (end < 0) return Pair("", 443)
        val host = a.substring(1, end)
        val rest = a.substring(end + 1)
        val p = if (rest.isEmpty()) 443 else if (rest.startsWith(":")) port(rest.substring(1)) else null
        return if (p == null) Pair("", 443) else Pair(host, p)
    }
    val host = a.substringBefore(':')
    val p = if (a.contains(':')) port(a.substringAfter(':')) else 443
    return if (p == null) Pair("", 443) else Pair(host, p)
}

/**
 * Accept until [server] is closed. A failed accept() on an open socket (EMFILE, ECONNABORTED...) is retried after [retryDelayMs]:
 * ending the loop would leave the VPN routing every connection into a proxy that no longer listens.
 * A handler that throws costs only its own client; a rejected task (pool shut down) ends the loop.
 */
internal fun acceptLoop(server: ServerSocket, onClient: (Socket) -> Unit, retryDelayMs: Long = 100) {
    while (!server.isClosed) {
        val client = try { server.accept() } catch (e: java.io.IOException) {
            if (server.isClosed) return
            ProxyLog.w("accept failed, retrying: ${e.message}")
            try { Thread.sleep(retryDelayMs) } catch (_: InterruptedException) { return }
            continue
        }
        try {
            client.tcpNoDelay = true
            onClient(client)
        } catch (e: OutOfMemoryError) {
            /* no thread for this connection (pthread_create failed): refuse it, keep listening; other errors are not ours to swallow */
            if (!isThreadStartFailure(e)) throw e
            ProxyLog.w("no thread for a connection, refused")
            try { client.close() } catch (_: Exception) {}
            try { Thread.sleep(retryDelayMs) } catch (_: InterruptedException) { return }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            ProxyLog.w("accept loop ends: handler pool rejected a connection")
            try { client.close() } catch (_: Exception) {}
            return
        } catch (e: Exception) {
            /* class name only: the message can carry a host name */
            ProxyLog.w("client handler failed to start: ${e.javaClass.simpleName}")
            try { client.close() } catch (_: Exception) {}
        }
    }
}

/** Request headers the plain-HTTP fallback may pass to the origin: never the proxy token, proxy credentials or hop-by-hop connection headers. */
internal fun plainForwardHeaders(headers: List<String>): List<String> {
    val drop = setOf("proxy-connection", "connection", "proxy-authorization", ProxyAuth.HEADER.lowercase())
    return headers.filterNot { it.substringBefore(':').trim().lowercase() in drop }
}

/** The request the plain-HTTP fallback sends to the origin. The head was read as ISO-8859-1 (one char per byte), so it goes out as ISO-8859-1: UTF-8 would turn every byte above 127 into two. */
internal fun plainRequestBytes(reqLine: String, headers: List<String>): ByteArray {
    val sb = StringBuilder(reqLine).append("\r\n")
    plainForwardHeaders(headers).forEach { sb.append(it).append("\r\n") }
    sb.append("Connection: close\r\n\r\n")
    return sb.toString().toByteArray(Charsets.ISO_8859_1)
}

internal const val HEAD_TOTAL_MS = 15_000L
/** Cap on one read while the request head is arriving; the HEAD_TOTAL_MS budget is what actually governs. */
internal const val CLIENT_HEAD_READ_MS = 30_000

/**
 * Read a request head until CRLFCRLF (capped at 16 KiB). soTimeout limits one read only, so a client dribbling a byte
 * every few seconds could hold a pool thread for hours: [totalMs] bounds the whole head. Throws SocketTimeoutException.
 */
internal fun readRequestHead(inp: InputStream, totalMs: Long = HEAD_TOTAL_MS, clock: () -> Long = System::currentTimeMillis): ByteArray? {
    val start = clock()
    val buf = java.io.ByteArrayOutputStream(1024)
    var tail = 0
    while (buf.size() < 16 * 1024) {
        val b = inp.read()
        if (b == -1) return null   /* cut by EOF: never hand back half a head as if it were complete */
        buf.write(b)
        tail = (tail shl 8) or b
        if (tail == 0x0D0A0D0A) break
        if (clock() - start > totalMs) throw java.net.SocketTimeoutException("request head too slow")
    }
    /* 16 KiB without CRLFCRLF: a cut head would be treated as complete and its remaining bytes forwarded as tunnel data */
    return if (tail == 0x0D0A0D0A) buf.toByteArray() else null
}

/** stop() can run before startBlocking has bound its socket (service destroyed while the proxy starts): then the socket must not stay open. */
internal fun publishUnlessStopped(server: ServerSocket, stopped: () -> Boolean, publish: (ServerSocket) -> Unit): Boolean {
    publish(server)
    if (stopped()) { try { server.close() } catch (_: Exception) {}; return false }
    return true
}

/** A loopback-only listening socket on a port the OS picks. A fixed port is a port another app on the phone can hold first: then the
 *  bind fails and the filter never starts. The proxy publishes the port it got as [ProxyServer.boundPort]. */
internal fun bindLoopback(backlog: Int = 64): ServerSocket = ServerSocket(0, backlog, InetAddress.getByName("127.0.0.1"))

class ProxyServer(
    private val vpn: VpnService
) {
    /* bounded: a flood of connections is closed at the door instead of growing threads without limit */
    private val pool = java.util.concurrent.ThreadPoolExecutor(0, MAX_HANDLER_THREADS, 60L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.SynchronousQueue())
    private val certs = Certs(vpn)
    private val injector = PageInjector(vpn)
    private val origins = OriginPool(vpn)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var idleSweep: java.util.concurrent.ScheduledFuture<*>? = null
    @Volatile private var caWatch: java.util.concurrent.ScheduledFuture<*>? = null
    @Volatile private var stopped = false
    /** The port the loopback socket actually bound to (0 until it is bound, and again after stop()): the bridge reads it for every CONNECT. */
    @Volatile var boundPort: Int = 0
        private set
    val isStopped: Boolean get() = stopped

    fun startBlocking() {
        /* leaf keys/contexts and one origin connection for the two hosts that matter, off the accept thread */
        thread(isDaemon = true, name = "ytf-prewarm") {
            try {
                certs.prewarm(listOf("m.youtube.com", "www.youtube.com"))
                origins.warm("m.youtube.com"); origins.warm("www.youtube.com")
            } catch (e: Throwable) { ProxyLog.w("prewarm skipped: " + e.javaClass.simpleName) }   /* a warm-up is optional: never end the process for it */
        }
        idleSweep = Watch.every(10_000) { origins.sweepIdle() }   /* idle origin sockets past their TTL are closed even when their host is never borrowed again */
        if (stopped) idleSweep?.cancel(false)   /* stop() ran before this field was set: it had nothing to cancel */
        /* The pause must end by itself once the CA is trusted. Home only sees a transition (not installed -> installed) while it is
           composed, so a CA installed from Settings while the app was killed or in the background left the pause and the notice on,
           with filtering off, even though the store held the CA (2026-12-13, clean install). Only runs while paused: the store scan
           costs a keystore read, and a missing or unreadable store leaves the pause alone. */
        caWatch = Watch.every(10_000) { if (CaTrustState.paused) CaTrustState.recheck(isCaInstalledOrNull(vpn)) }
        if (stopped) caWatch?.cancel(false)
        val server = bindLoopback()
        boundPort = server.localPort   /* set before the socket is published: a bridge that connects at once must not read 0 */
        if (!publishUnlessStopped(server, { stopped }) { serverSocket = it }) { boundPort = 0; ProxyLog.i("proxy stopped before it bound; socket released"); return }
        ProxyLog.i("YTFocus proxy listening on 127.0.0.1:${server.localPort}")
        try {
            acceptLoop(server, { c ->
                val tAccept = System.nanoTime()
                if (!submitOrClose(pool, c) { TtfbLog.i("TTFB accept-to-handler " + String.format(java.util.Locale.US, "%.1f", (System.nanoTime() - tAccept) / 1e6) + "ms"); handle(c) }) {
                    val n = poolRefused.incrementAndGet()
                    if (shouldLogRefusal(n)) ProxyLog.w("handler pool full, refused connection #$n")
                }
            })

        } catch (e: Exception) {
            ProxyLog.i("proxy accept loop ended: ${e.message}")
        }
    }

    /** Forget pooled origin connections after a network change. */
    fun dropOrigins() = origins.clear()

    /** Close running tunnels and MITM sessions (their origin sockets belong to a network that is gone). */
    fun resetLive() = live.closeAll()

    fun stop() {
        stopped = true
        boundPort = 0   /* 0 = not serving: a bridge that reads it now fails its CONNECT at once, like a closed socket */
        idleSweep?.cancel(false)
        caWatch?.cancel(false)
        live.closeAll()   /* running tunnels and MITM sessions end now, not at their idle limit */
        try { serverSocket?.close() } catch (_: Exception) {}
        pool.shutdownNow()
        origins.shutdown()   /* idle origin sockets and late warm-ups end with the proxy (raw socket first: this runs inside tearDown, on the main thread for a user Stop) */
    }

    /* ---------------- connection handling ---------------- */

    private val live = LiveSockets()

    private fun handle(client: Socket) {
        if (!live.addOrClose(client) { stopped }) return   /* stop() already ran closeAll: this one would stay open and untracked */
        try {
            /* a local app that connects and never finishes its request head must not pin a thread forever */
            client.soTimeout = CLIENT_HEAD_READ_MS
            val raw = client.inputStream
            /* byte-wise head read: no read-ahead, so no TLS bytes are ever swallowed
               before the socket is wrapped */
            val head = readHead(raw) ?: return
            val headStr = String(head, Charsets.ISO_8859_1)
            val first = headStr.substringBefore("\r\n")
            if (!ProxyAuth.ok(headStr)) {
                client.outputStream.write("HTTP/1.1 407 Proxy Authentication Required\r\nConnection: close\r\nContent-Length: 0\r\n\r\n".toByteArray())
                client.outputStream.flush()
                return
            }
            client.soTimeout = 0
            if (first.startsWith("CONNECT")) {
                val (host, port) = parseAuthority(first.split(' ').getOrElse(1) { "" })
                if (host.isEmpty()) return
                client.outputStream.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                client.outputStream.flush()
                if (FilterConfig.isTarget(host) && !failPolicy.shouldTunnel(host, System.currentTimeMillis())) {
                    com.ytfocus.app.inject.InjectEvidence.tracker.youtubeConnect(System.currentTimeMillis())   /* only a host we actually decrypt counts: a paused (tunnelled) host does not */
                    try {
                        if (!guardedTunnel(mitmLimiter, client) { mitm(client, host) }) {
                            val n = mitmLimiter.noteRefused()
                            if (shouldLogRefusal(n)) ProxyLog.w("MITM session cap reached, refused connection #$n")   /* closed, not tunnelled: filtering is not weakened, an extra connection is refused */
                        }
                    }
                    catch (e: ForgeFailed) {
                        /* the ClientHello is still unread: pass the connection through blind rather than drop it */
                        ProxyLog.w("forge failed for $host, passing through: ${e.message}")
                        com.ytfocus.app.inject.InjectEvidence.tracker.blindFallback(System.currentTimeMillis())   /* counted: this YouTube connection is NOT filtered */
                        tunnel(client, raw, host, port)
                    } catch (e: MitmHandshakeFailed) {
                        /* the browser rejected our certificate: CA removed or never trusted */
                        if (failPolicy.recordHandshakeFailure(host, System.currentTimeMillis())) {
                            ProxyLog.w("TLS handshake rejected repeatedly for $host; passing it through for 5 min")
                        }
                        throw e
                    }
                } else tunnel(client, raw, host, port)
            } else {
                /* plain HTTP: relay once, then close (YouTube is HTTPS; this is a fallback) */
                plainOnce(client, headStr)
            }
        } catch (e: Exception) {
            ProxyLog.d("connection ended: ${e.message}")
        } catch (e: OutOfMemoryError) {
            /* heap exhausted inside this connection (a thread-start failure is refused earlier): an uncaught Error on a pool thread ends the whole app process on Android, so drop this one connection (finally closes it and gives the budget back) and keep the proxy up */
            ProxyLog.w("out of memory in a connection, dropped")
        } finally {
            live.remove(client)
            try { client.close() } catch (_: Exception) {}
        }
    }

    /* read request head until CRLFCRLF (capped), one byte at a time */
    private fun readHead(inp: InputStream): ByteArray? = readRequestHead(inp)

    private val failPolicy = MitmFailPolicy().also { CaTrustState.policy = it }

    private fun mitm(client: Socket, host: String) = mitmServe(client, host, certs, origins, injector,
        onHandshakeOk = { failPolicy.recordHandshakeSuccess(host) })

    /** Blind bidirectional copy for hosts we do not filter (video streams, other sites). */
    private val tunnelLimiter = TunnelLimiter(MAX_TUNNELS)
    private val mitmLimiter = TunnelLimiter(MAX_MITM_SESSIONS)
    private val poolRefused = java.util.concurrent.atomic.AtomicInteger()

    private fun tunnel(client: Socket, clientIn: InputStream, host: String, port: Int) {
        if (!guardedTunnel(tunnelLimiter, client) { tunnelInner(client, clientIn, host, port) }) {
            val n = tunnelLimiter.noteRefused()
            if (shouldLogRefusal(n)) ProxyLog.w("tunnel cap reached, refused connection #$n")   /* no host name in the log */
        }
    }

    private fun tunnelInner(client: Socket, clientIn: InputStream, host: String, port: Int) {
        val up = Socket().openOrClose { vpn.protect(it); it.tcpNoDelay = true; it.connect(boundedAddress(host, port), ORIGIN_CONNECT_TIMEOUT_MS) }
        Tunnel.run(client, clientIn, up)
    }

    private fun plainOnce(client: Socket, head: String) = relayPlainOnce(client, head, { h, pt ->
        Socket().openOrClose { vpn.protect(it); it.connect(boundedAddress(h, pt), ORIGIN_CONNECT_TIMEOUT_MS) }
    })
}