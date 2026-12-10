package com.ytfocus.app.proxy

import java.net.InetSocketAddress
import java.net.Socket
import javax.net.SocketFactory
import javax.net.ssl.SSLSocketFactory

/* Test support. Every test that relays through a real OriginPool leaves keep-alive TLS sockets idle in it (client end plus the fake origin's end, two
   file descriptors each, and a server thread blocked on read). @After closed only the ServerSocket, so the sockets lived until a GC happened to
   close them. One JVM runs the whole suite with `ulimit -n` 1024: after a few hundred relay tests it ran out of descriptors and every later Http1
   test failed with connect/accept errors, although each passes alone. TrackedPool is a drop-in OriginPool; closeAll() in @After frees its sockets. */
internal object ProxyTestPools {
    private val pools = java.util.Collections.synchronizedList(ArrayList<OriginPool>())
    fun add(p: OriginPool) { pools.add(p) }
    fun count(): Int = pools.size
    /** Closes every idle socket of every pool made since the last call. Safe to call twice. */
    fun closeAll() {
        val all = synchronized(pools) { pools.toList().also { pools.clear() } }
        for (p in all) try { p.clear() } catch (_: Throwable) {}
    }
}

internal class TrackedPool(
    protect: (Socket) -> Unit,
    route: ((String, Int) -> InetSocketAddress)? = null,
    sslFactory: () -> SSLSocketFactory = { SSLSocketFactory.getDefault() as SSLSocketFactory },
    readTimeoutMs: Int = 30_000,
    idleTtlMs: Long = 30_000,
    recheckAfterMs: Long = 1_000,
    clock: () -> Long = { System.nanoTime() / 1_000_000 },
    newSocket: () -> Socket = { SocketFactory.getDefault().createSocket() },
    dns: (String) -> Array<java.net.InetAddress> = { java.net.InetAddress.getAllByName(it) },
    dnsTimeoutMs: Long = DNS_TIMEOUT_MS
) : OriginPool(protect, route, sslFactory, readTimeoutMs, idleTtlMs, recheckAfterMs, clock, newSocket, dns, dnsTimeoutMs) {
    init { ProxyTestPools.add(this) }
}
