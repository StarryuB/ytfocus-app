package com.ytfocus.app.proxy

import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread

/** Blind bidirectional copy between the browser and an origin we do not filter (video streams, other sites). */
internal object Tunnel {
    const val IDLE_MS = 300_000

    /** Returns when either side ends, or when BOTH directions have been silent for [idleMs]
     *  (a half-open peer, e.g. a dead Wi-Fi link, would otherwise hold two threads and two sockets forever).
     *  Activity in either direction keeps the tunnel alive, so a long one-way download is not cut. */
    fun run(client: Socket, clientIn: InputStream, up: Socket, idleMs: Int = IDLE_MS) {
        val last = AtomicLong(System.nanoTime())
        val poll = minOf(1000, maxOf(100, idleMs / 4))
        try { client.soTimeout = poll; up.soTimeout = poll } catch (_: Exception) {}
        /* a write that blocks (the browser stopped reading) never reaches the idle check in transfer(): the watchdog closes both sockets after idleMs of it */
        val closeBoth = { try { up.close() } catch (_: Exception) {}; try { client.close() } catch (_: Exception) {} }
        val gUp = StallGuardOut(up.outputStream, idleMs.toLong(), onStall = closeBoth); val gDown = StallGuardOut(client.outputStream, idleMs.toLong(), onStall = closeBoth)
        Watch.add(gUp); Watch.add(gDown)
        val t = thread(name = "tunnel-up", isDaemon = true) {
            transfer(clientIn, gUp, client, up, last, idleMs, "browser->origin")
        }
        try { transfer(up.inputStream, gDown, up, client, last, idleMs, "origin->browser") } finally { Watch.remove(gUp); Watch.remove(gDown) }
        /* the origin side is done: close `up` at once so the browser->origin thread, blocked in read(), sees a closed
           socket on its next poll instead of holding the tunnel for the whole idle window */
        try { up.close() } catch (_: Exception) {}
        try { t.join(10_000) } catch (_: Exception) {}
        try { client.close() } catch (_: Exception) {}
    }

    private fun transfer(src: InputStream, dst: OutputStream, srcSock: Socket, dstSock: Socket, last: AtomicLong, idleMs: Int, dir: String) {
        val buf = ByteArray(32 * 1024)
        var why = "eof"   /* debug-only reason code: no host, no text from the network */
        try {
            while (true) {
                val r = try { src.read(buf) } catch (e: SocketTimeoutException) {
                    if (srcSock.isClosed || dstSock.isClosed) { why = "closed"; break }   /* Stop or a network change closed one side: do not wait out the idle limit for an origin that never answers our half-close */
                    if ((System.nanoTime() - last.get()) / 1_000_000 >= idleMs) { why = "idle"; break }
                    continue
                }
                if (r == -1) break
                last.set(System.nanoTime())
                dst.write(buf, 0, r)
                dst.flush()
                last.set(System.nanoTime())   /* a write that took long counts as activity: it ended, it was not silence */
            }
        } catch (e: Exception) {
            why = e.javaClass.simpleName
        } catch (_: OutOfMemoryError) {   /* heap OOM in one tunnel direction: end this tunnel only; an uncaught Error ends the process */
        } finally {
            com.ytfocus.app.Dbg.d("YTFocus", "tunnel $dir ended: $why")
            try { dstSock.shutdownOutput() } catch (_: Exception) {}
            try { srcSock.shutdownInput() } catch (_: Exception) {}
        }
    }
}

/** Runs [setup] (protect, connect...) on a fresh socket. If it throws, the socket is closed first: an unconnected socket still holds a file descriptor. */
internal fun <S : Socket> S.openOrClose(setup: (S) -> Unit): S { try { setup(this) } catch (e: Throwable) { try { close() } catch (_: Exception) {}; throw e }; return this }

/** Client sockets of the connections being served, so stop() can end them: closing the listener does not end a running tunnel. */
internal class LiveSockets {
    private val set = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    val size: Int get() = set.size
    fun add(s: Socket) { set.add(s) }
    fun remove(s: Socket) { set.remove(s) }
    /** Adds [s], then looks at the stop flag: stop() sets it before closeAll, so either closeAll sees [s] or this call does. False (and closed) when stopped. */
    fun addOrClose(s: Socket, stopped: () -> Boolean): Boolean {
        set.add(s)
        if (!stopped()) return true
        set.remove(s); try { s.close() } catch (_: Exception) {}
        return false
    }
    /** Each socket leaves the set as it is closed: a socket added meanwhile stays tracked instead of being forgotten by a final clear(). */
    fun closeAll() { for (s in set.toList()) { set.remove(s); try { s.close() } catch (_: Exception) {} } }
}
