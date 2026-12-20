package com.ytfocus.app.proxy

import android.net.VpnService
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/** One read from an origin. Long-polled /youtubei answers (live chat) hold the response near this: raise only with rig numbers. */
internal const val ORIGIN_READ_TIMEOUT_MS = 30_000
/** TCP connect to an origin (the tunnel and the plain relay use the same). */
internal const val ORIGIN_CONNECT_TIMEOUT_MS = 15_000
/** At most this many addresses of one host are tried inside one connect budget: a name with ten dead records must not hold the relay thread for ten timeouts. */
internal const val ORIGIN_ADDRESS_TRIES = 3
/** Total deadline for the TLS handshake with an origin: a ServerHello dripped one byte at a time would otherwise stay inside the per-read soTimeout for ever and hold a handler thread. */
internal const val ORIGIN_HANDSHAKE_MS = 15_000L
/** Longest an origin name lookup may take before the connect fails (the TCP connect timeout does not cover it). */
internal const val DNS_TIMEOUT_MS = 5_000L

/** Small pool of keep-alive TLS connections to origin servers, one deque per host. */
open class OriginPool(
    private val protect: (java.net.Socket) -> Unit,
    /** Where to really connect for (host, port). Tests point it at a local fake origin. */
    private val route: ((String, Int) -> InetSocketAddress)? = null,
    private val sslFactory: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory },
    private val readTimeoutMs: Int = ORIGIN_READ_TIMEOUT_MS,
    /** An idle socket older than this is closed instead of reused (origins and NATs drop idle connections silently). */
    private val idleTtlMs: Long = 30_000,
    /** Idle sockets older than this are probed (one 1 ms read) before reuse. 0 = every reuse: available() counts only bytes already decrypted, so it cannot show a byte or a hang-up that has reached the socket but was not read; only a read can. */
    private val recheckAfterMs: Long = 0,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    /** The plain socket under TLS. Tests pass one they can inspect. */
    private val newSocket: () -> java.net.Socket = { javax.net.SocketFactory.getDefault().createSocket() },
    /** Name lookup used when [route] is null (production). Tests inject a slow or failing one. */
    private val dns: (String) -> Array<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it) },
    private val dnsTimeoutMs: Long = DNS_TIMEOUT_MS,
    /** Total deadline of one origin TLS handshake, see ORIGIN_HANDSHAKE_MS. Tests shorten it. */
    private val handshakeMs: Long = ORIGIN_HANDSHAKE_MS
) {
    constructor(vpn: VpnService) : this({ vpn.protect(it) })

    /** Counts network changes (clear()). A socket remembers the count when its connect began: after a change it belongs to the old network and is never pooled again. */
    @Volatile private var generation = 0
    private val born = java.util.Collections.synchronizedMap(java.util.WeakHashMap<SSLSocket, Int>())
    private fun connectStamped(host: String, port: Int): SSLSocket {
        val g = generation
        return connect(host, port).also { born[it] = g }
    }
    /** The plain socket under each TLS socket this pool connected: a stall guard closes it first, so a blocked write fails at once and the TLS close has no alert to wait on. */
    private val rawOf = java.util.Collections.synchronizedMap(java.util.WeakHashMap<SSLSocket, java.net.Socket>())
    fun raw(s: SSLSocket): java.net.Socket? = rawOf[s]
    private fun fromOldNetwork(s: SSLSocket): Boolean = born[s]?.let { it != generation } ?: false

    private class Idle(val sock: SSLSocket, val since: Long)
    private val idle = ConcurrentHashMap<String, ArrayDeque<Idle>>()
    /** A connection being opened ahead of the request that will use it. A request that arrives meanwhile claims it and waits instead of opening a second one. */
    /** How long a request waits for a warm-up connection it claimed (tests shorten it). */
    @Volatile internal var warmWaitMs = 16_000L
    private class Warm { val result = java.util.concurrent.CompletableFuture<SSLSocket>(); var claimed = false }
    private val warming = HashMap<String, Warm>()

    /** Bytes already waiting on an idle socket are unsolicited (the origin never sends without a request): the socket is out of sync and must not be reused. */
    private fun hasUnsolicited(s: SSLSocket): Boolean = try { s.inputStream.available() > 0 } catch (_: Exception) { true }

    /** False when the socket is past its TTL, or the origin hung up while it sat idle (probed with a 1 ms read: a byte or EOF means unusable). */
    private fun usable(e: Idle): Boolean {
        val s = e.sock
        if (s.isClosed || s.isInputShutdown || s.isOutputShutdown) return false
        val age = clock() - e.since
        if (age > idleTtlMs) return false
        if (hasUnsolicited(s)) return false
        if (age < recheckAfterMs) return true
        return try {
            val old = s.soTimeout
            s.soTimeout = 1
            try { s.inputStream.read(); false } catch (_: java.net.SocketTimeoutException) { true } finally { s.soTimeout = old }
        } catch (_: Exception) { false }
    }

    /* Idle sockets are taken under the lock; a fresh connect (TCP + TLS, up to
       15s) happens OUTSIDE it, so one slow origin cannot stall every other request. */
    fun borrow(host: String, port: Int, fresh: Boolean = false): Pair<SSLSocket, Boolean> {
        if (fresh) {
            /* a retry after a stale pooled socket: its idle siblings went through the same silence, so none of them is trusted; drop them and open a new connection */
            val dead = synchronized(this) { idle.remove(host)?.toList().orEmpty() }
            dead.forEach { try { it.sock.close() } catch (_: Exception) {} }
        }
        while (!fresh) {
            val e = synchronized(this) { idle[host]?.removeFirstOrNull() } ?: break
            if (usable(e)) return e.sock to true
            try { e.sock.close() } catch (_: Exception) {}
        }
        val w = synchronized(this) { warming[host]?.also { it.claimed = true; warming.remove(host) } }
        if (w != null) {
            try {
                val ws = w.result.get(warmWaitMs, java.util.concurrent.TimeUnit.MILLISECONDS)
                /* the network changed while it was connecting: it belongs to the old one */
                if (!fromOldNetwork(ws)) return ws to false
                try { ws.close() } catch (_: Exception) {}
            } catch (_: Exception) {
                /* the warm-up failed or took longer than we wait: connect on our own. A socket it finishes later has no taker: close it when it arrives. */
                w.result.whenComplete { late, _ -> if (late != null) try { late.close() } catch (_: Exception) {} }
            }
        }
        return connectStamped(host, port) to false
    }

    /** Open one connection to [host] in the background and keep it idle, unless one is already idle or on its way. Best effort; failures are ignored. */
    fun warm(host: String, port: Int = 443) {
        val w = Warm()
        synchronized(this) {
            if (idle[host]?.isNotEmpty() == true || warming.containsKey(host)) return
            if (warming.size >= MAX_WARMING) return   /* best effort: past the cap the borrower connects on its own, and the thread/FD ceilings hold whatever the page does */
            warming[host] = w
        }
        Thread {
            val r: Result<SSLSocket> = runCatching { connectStamped(host, port) }
            /* the handoff runs OUTSIDE the lock: giveBack can close a dropped socket (a TLS alert write that can stall on a dead
               origin) and completing the result runs the borrower's callbacks inline; neither may hold the pool lock (the rule clear() and sweepIdle() already follow) */
            val handoff: (() -> Unit)? = synchronized(this) {
                if (warming[host] === w) warming.remove(host)
                if (w.claimed) ({ r.fold({ w.result.complete(it) }, { w.result.completeExceptionally(it) }) })
                else r.fold({ s -> ({ giveBack(host, s) }) }, { null })
            }
            handoff?.invoke()
        }.apply { isDaemon = true; name = "ytf-warm-$host" }.start()
    }

    /** Drop every idle connection (e.g. after the underlying network changed). */
    fun clear() {
        /* taken under the lock, closed outside it like every other path: a close writes a TLS alert and must not stall borrow/giveBack of other hosts */
        val gone = synchronized(this) {
            generation++
            val l = idle.values.flatMap { q -> q.map { it.sock } }
            idle.clear()
            l
        }
        gone.forEach { try { it.close() } catch (_: Exception) {} }
    }

    /** The proxy stopped: end every idle connection now and drop any socket still connecting (a bumped generation sends it away when it comes back).
     *  The plain socket is closed first so the TLS close has no alert to wait on: this runs inside tearDown. */
    fun shutdown() {
        val gone = synchronized(this) {
            generation++
            val l = idle.values.flatMap { q -> q.map { it.sock } }
            idle.clear()
            l
        }
        gone.forEach { try { raw(it)?.close() } catch (_: Exception) {}; try { it.close() } catch (_: Exception) {} }
    }

    /** Idle sockets across all hosts. */
    fun idleCount(): Int = synchronized(this) { idle.values.sumOf { it.size } }

    /** Unread bytes on a socket that finished its exchange: the next response would start in the middle of something else. */
    private fun dirty(s: SSLSocket): Boolean = try { s.inputStream.available() > 0 } catch (_: Exception) { true }

    /** Close idle sockets past [idleTtlMs] (or already dead). Removed under the lock, closed outside it, so a borrower can never get one the sweep is closing. Returns how many. */
    fun sweepIdle(): Int {
        val gone = ArrayList<SSLSocket>()
        synchronized(this) {
            val now = clock()
            for (q in idle.values) {
                val old = q.filter { now - it.since > idleTtlMs || it.sock.isClosed || it.sock.isInputShutdown || it.sock.isOutputShutdown }
                if (old.isNotEmpty()) { q.removeAll(old.toSet()); old.forEach { gone.add(it.sock) } }
            }
            idle.entries.removeAll { it.value.isEmpty() }
        }
        gone.forEach { try { it.close() } catch (_: Exception) {} }
        return gone.size
    }

    fun giveBack(host: String, s: SSLSocket) {
        val drop = ArrayList<SSLSocket>()
        synchronized(this) {
            val nowMs = clock()
            /* sockets idle past their TTL are only noticed on borrow; a host never visited again would keep its FDs open: sweep them here */
            for (dq in idle.values) { val it = dq.iterator(); while (it.hasNext()) { val e = it.next(); if (nowMs - e.since > idleTtlMs) { it.remove(); drop.add(e.sock) } } }
            if (fromOldNetwork(s) || s.isClosed || s.isInputShutdown || s.isOutputShutdown || hasUnsolicited(s)) drop.add(s)
            else {
                val q = idle.getOrPut(host) { ArrayDeque() }
                if (q.size >= MAX_IDLE_PER_HOST) drop.add(s)
                else {
                    q.addLast(Idle(s, clock()))
                    /* over the total: the oldest idle socket of any host goes first */
                    while (idle.values.sumOf { it.size } > MAX_IDLE_TOTAL) {
                        val oldest = idle.values.filter { it.isNotEmpty() }.minByOrNull { it.first().since } ?: break
                        drop.add(oldest.removeFirst().sock)
                    }
                    idle.entries.removeAll { it.value.isEmpty() }
                }
            }
        }
        drop.forEach { try { it.close() } catch (_: Exception) {} }
    }

    open fun connect(rawHost: String, port: Int): SSLSocket {
        /* the CONNECT authority may be "www.youtube.com." (FilterConfig.isTarget accepts one trailing dot): SNIHostName refuses a trailing dot, so the handshake failed and the page got a 502.
           RFC 6066 3: the SNI is the host name without it; RFC 6125 6.4: the reference identity is the same name. Lower case too. The pool key stays the caller's string. */
        val host = rawHost.trim().trimEnd('.').lowercase(java.util.Locale.ROOT)
        if (host.isEmpty()) throw java.io.IOException("empty origin host")
        val t0 = System.nanoTime()
        val addrs = route?.let { listOf(it(host, port)) }
            ?: BoundedDns.resolveAll(host, dnsTimeoutMs, dns).map { InetSocketAddress(it, port) }
        val plain = connectAny(host, addrs)
        val t1 = System.nanoTime()
        /* a failed handshake must not leave the connected socket open */
        /* the handshake as a whole gets one deadline (like the client side): a drip-fed ServerHello must not hold the thread past handshakeMs */
        val hsDone = java.util.concurrent.atomic.AtomicBoolean(false)
        /* the deadline task, once running, ignores cancel(false): only this flag keeps it from closing a live socket */
        val hsKill = Watch.closeAfter(handshakeMs, plain) { hsDone.get() }
        try {
            val s = sslFactory().createSocket(plain, host, port, true) as SSLSocket
            rawOf[s] = plain
            val p = s.sslParameters
            p.applicationProtocols = arrayOf("http/1.1")
            p.serverNames = listOf(SNIHostName(host))
            hardenParams(p)
            s.sslParameters = p
            s.startHandshake()
            hsDone.set(true)
            TtfbLog.i("TTFB connect " + host + " tcp=" + String.format(java.util.Locale.US, "%.1f", (t1 - t0) / 1e6) + "ms tls=" + String.format(java.util.Locale.US, "%.1f", (System.nanoTime() - t1) / 1e6) + "ms")
            return s
        } catch (e: Throwable) {
            try { plain.close() } catch (_: Exception) {}
            throw e
        } finally { hsKill.cancel(false) }
    }

    /**
     * The first address of [addrs] that accepts the connection, in resolver order, at most [ORIGIN_ADDRESS_TRIES] of them
     * and all inside one [ORIGIN_CONNECT_TIMEOUT_MS] budget. A host name with several addresses is the normal case (youtube.com
     * has many): a stale record, or an IPv6 address the network advertises and does not route, used to fail the page for as long
     * as the resolver kept it first. Each attempt gets its own socket, protected on its own and closed when its connect fails.
     */
    private fun connectAny(host: String, addrs: List<InetSocketAddress>): java.net.Socket {
        val tries = addrs.take(ORIGIN_ADDRESS_TRIES)
        if (tries.isEmpty()) throw java.io.IOException("no address for $host")
        val deadline = System.nanoTime() + ORIGIN_CONNECT_TIMEOUT_MS * 1_000_000L
        var last: java.io.IOException? = null
        var i = 0
        while (i < tries.size) {
            val leftMs = (deadline - System.nanoTime()) / 1_000_000L
            if (leftMs <= 0) break
            val a = tries[i]
            try {
                val s = newSocket().openOrClose {
                    protect(it)
                    it.tcpNoDelay = true
                    it.soTimeout = readTimeoutMs
                    it.connect(a, leftMs.coerceAtLeast(1L).coerceAtMost(ORIGIN_CONNECT_TIMEOUT_MS.toLong()).toInt())
                }
                /* a fallback is worth a line in the log: it says the first record of this host is not usable from this network */
                if (i > 0) ProxyLog.i("origin " + host + ": address " + (i + 1) + " of " + tries.size + " answered after " + i + " failed (" + (last?.message ?: "") + ")")
                return s
            } catch (e: java.io.IOException) {
                last = e
                i++
            }
        }
        val why = if (last == null) "no time left in the connect budget" else (last.message ?: last.javaClass.simpleName)
        throw java.io.IOException("connect to " + host + " failed on " + i + " address(es): " + why, last)
    }

    companion object {
        const val MAX_IDLE_PER_HOST = 8
        const val MAX_IDLE_TOTAL = 32
        /** At most this many warm-up connects run at once (one per MITM'd host, MitmSession.kt). Picked to match BoundedDns parallelism (4): a warmer past the resolver's 4 slots fails there at once anyway, so a bigger cap buys nothing and a smaller one skips a useful pre-connect. */
        const val MAX_WARMING = 4
        /* The default SSLSocket checks the chain but NOT that the certificate matches
           the host; without this an upstream certificate for any other site would be
           accepted (and then re-served to the browser under a trusted YTFocus cert). */
        fun hardenParams(p: javax.net.ssl.SSLParameters) { p.endpointIdentificationAlgorithm = "HTTPS" }
    }
}

/** Name lookups with a deadline. InetSocketAddress(host, port) resolves inside its constructor, before any connect timeout applies, so a stalled resolver would hold the relay thread for as long as the system resolver likes. At most 4 lookups run at once (daemon threads); a 5th fails at once; a lookup past its deadline is cancelled (interrupted). */
internal object BoundedDns {
    private val seq = java.util.concurrent.atomic.AtomicInteger()
    private val pool = java.util.concurrent.ThreadPoolExecutor(0, 4, 10L, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.SynchronousQueue()) { r ->
        Thread(r, "ytf-dns-" + seq.incrementAndGet()).apply { isDaemon = true }
    }
    /** Every address the name has, in resolver order: the caller decides how many of them to try (see OriginPool.connectAny). */
    fun resolveAll(host: String, timeoutMs: Long, dns: (String) -> Array<java.net.InetAddress>): List<java.net.InetAddress> {
        val f = try { pool.submit(java.util.concurrent.Callable { dns(host) }) } catch (e: java.util.concurrent.RejectedExecutionException) { throw java.net.UnknownHostException("resolver busy: $host") }
        try {
            val a = f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
            if (a.isEmpty()) throw java.net.UnknownHostException(host)
            return a.toList()
        } catch (e: java.util.concurrent.TimeoutException) {
            f.cancel(true); throw java.net.SocketTimeoutException("DNS lookup for $host took over $timeoutMs ms")
        } catch (e: java.util.concurrent.ExecutionException) {
            throw (e.cause as? java.io.IOException) ?: java.net.UnknownHostException(host + ": " + e.cause)
        } catch (e: InterruptedException) {
            f.cancel(true); Thread.currentThread().interrupt(); throw java.io.IOException("interrupted during DNS lookup for $host")
        }
    }
    fun resolve(host: String, timeoutMs: Long, dns: (String) -> Array<java.net.InetAddress>): java.net.InetAddress = resolveAll(host, timeoutMs, dns).first()
}

/** Where to connect for [host]:[port]: the name is resolved through BoundedDns (deadline, at most 4 lookups at once), never inside InetSocketAddress(host, port). Used by the CONNECT tunnel and the plain-HTTP fallback. */
internal fun boundedAddress(host: String, port: Int, dnsTimeoutMs: Long = DNS_TIMEOUT_MS, dns: (String) -> Array<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it) }): InetSocketAddress =
    InetSocketAddress(BoundedDns.resolve(host, dnsTimeoutMs, dns), port)
