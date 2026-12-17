package com.ytfocus.app.vpn

import android.net.VpnService
import android.util.Log
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Minimal userspace TCP endpoint for the tun device. The VPN sets no HTTP proxy, so
 * the browser's TCP traffic all lands on tun0 (also a browser with proxy mode "direct"):
 * every TCP flow that reaches tun0 is terminated here, the TLS SNI is read from the
 * ClientHello, and the byte stream is handed to the local MITM proxy through a normal
 * CONNECT, so the proxy code does not change.
 *
 * Deliberately small: in-order receive only (out-of-order segments are dropped and the
 * client retransmits), no retransmission toward the client (tun is lossless), window
 * respected with a plain "bytes in flight <= peer window" rule, no TCP options except MSS.
 */
class TcpBridge(
    private val protect: (Socket) -> Unit,
    private val output: OutputStream,
    /** The local proxy's port, read for every CONNECT: the proxy binds a port the OS picks, so it is only known once it has started. */
    private val proxyPort: () -> Int,
    private val onSni: (String, Int) -> Unit = { _, _ -> },
) {
    /** The real thing: sockets are protect()-ed from the VPN, packets go to the tun fd. */
    constructor(vpn: VpnService, output: FileOutputStream, proxyPort: () -> Int, onSni: (String, Int) -> Unit = { _, _ -> }) :
        this({ vpn.protect(it) }, output, proxyPort, onSni)

    /** A port the caller already knows (tests). */
    constructor(protect: (Socket) -> Unit, output: OutputStream, proxyPort: Int, onSni: (String, Int) -> Unit = { _, _ -> }) :
        this(protect, output, { proxyPort }, onSni)

    /** Server-side initial sequence number source; tests pin it to exercise 2^32 wrap-around. */
    internal var isnSource: () -> Long = { java.util.Random().nextInt().toLong() and 0xFFFFFFFFL }

    internal var testLog: ((String) -> Unit)? = null

    /** True when Android Private DNS is set to a provider hostname: then a DNS-over-TLS flow (port 853) is the only DNS the
     *  phone has, so it is carried like any other non-YouTube TLS flow. Otherwise port 853 is refused at once so the system
     *  falls back to plain DNS, which our DNS relay can see. */
    /** (outerSni, dstIp) -> true when the destination is a known YouTube IP. Used only by EchWatch. */
    internal var isYtIp: (Int) -> Boolean = { false }
    /** IP also resolved for a non-YouTube name through the relay. Used only by EchWatch (shared Google front ends). */
    internal var isKnownOtherIp: (Int) -> Boolean = { false }
    /** Hosts the proxy decrypts. Everything else with an SNI goes straight to the browser's IP. Default true keeps the old routing. */
    internal var isMitmHost: (String) -> Boolean = { true }
    internal var strictPrivateDns: () -> Boolean = { false }
    /** Strict Private DNS provider host name (exempt from the DoH-name NXDOMAIN), or null. */
    internal var privateDnsHost: () -> String? = { null }
    /** Resolves one DNS message for a DNS-over-TCP flow (port 53); null = no answer (the client gets SERVFAIL). When set, port-53 flows are
     *  answered here: HTTPS/SVCB get NODATA locally (no ECH keys), the rest goes to this resolver, never raw to the client's chosen server. */
    @Volatile internal var dnsResolver: ((ByteArray) -> ByteArray?)? = null
    /** A DNS-over-TCP connection with no query for this long is reset. */
    @Volatile internal var dnsTcpIdleMs = 30_000L
    /** DNS-over-TCP flows at once (each holds a thread while it waits for the resolver); more are refused with RST. */
    @Volatile internal var maxDnsFlows = 64
    private fun logI(m: String) { testLog?.invoke(m); com.ytfocus.app.Dbg.i(TAG, m) }   // android.util.Log is absent in JVM tests
    private fun logD(m: String) { testLog?.invoke(m); com.ytfocus.app.Dbg.d(TAG, m) }

    companion object {
        private const val TAG = "YTFocus"
        private const val MSS = 1400
        /** Flows at once: 2 threads each (worker + upload pump). A browser opens at most about 6 connections per host, so 256 covers many tabs; the next SYN is answered with a RST at once. */
        internal const val MAX_FLOWS = 256
        /** Flows admitted at once: MAX_FLOWS on a heap of 256 MiB or more; fewer on a smaller heap (1.5 flows less per MiB below 256, never under 32): 64 at 128 MiB, 32 at 96 MiB. */
        internal fun flowLimit(heap: Long = com.ytfocus.app.proxy.HeapCap.maxMemory()): Int = (MAX_FLOWS - 3 * (MAX_FLOWS - (heap shr 20)) / 2).coerceIn(32L, MAX_FLOWS.toLong()).toInt()
        /** Bytes a flow may hold queued for its origin (the receive window it advertises): 65535 on a heap of 256 MiB or more, heap / 4096 below that (32768 at 128 MiB), never under 16 KiB. */
        internal fun upWindow(heap: Long = com.ytfocus.app.proxy.HeapCap.maxMemory()): Int = minOf(65535L, maxOf(16384L, heap / 4096)).toInt()
        /** Bytes of a flow's first flight collected to learn the SNI (held with one copy): 32 KiB on a heap of 128 MiB or more; below that the upload window, so a small heap gives up on TLS earlier and relays blind. */
        internal fun firstFlight(heap: Long = com.ytfocus.app.proxy.HeapCap.maxMemory()): Int = minOf(32768, upWindow(heap))
        /** Read buffer of a flow's worker: 16 KiB on a heap of 128 MiB or more, heap / 8192 below that, never under 8 KiB. */
        internal fun readBuffer(heap: Long = com.ytfocus.app.proxy.HeapCap.maxMemory()): Int = minOf(16384L, maxOf(8192L, heap / 8192)).toInt()
        private const val MASK = 0xFFFFFFFFL
        private val EMPTY = ByteArray(0)
        private const val F_FIN = 0x01
        private const val F_SYN = 0x02
        private const val F_RST = 0x04
        private const val F_PSH = 0x08
        private const val F_ACK = 0x10
    }

    private val flows = ConcurrentHashMap<Long, Flow>()
    /* same as a cached pool, but idle workers go after 10 s instead of 60 s, and never more than MAX_FLOWS workers: a flow that kill() already removed from the table can still have a running worker (a DNS flow finishes its resolve, up to 6 s), so the table alone does not bound the threads */
    private val pool = java.util.concurrent.ThreadPoolExecutor(0, MAX_FLOWS, 10L, TimeUnit.SECONDS, java.util.concurrent.SynchronousQueue()) { r -> Thread(r, "ytf-tcp").apply { isDaemon = true } }

    val activeFlows: Int get() = flows.size
    /** Worker threads currently running a flow (the pool keeps idle threads for 10 s, which is not a leak). */
    internal val busyWorkers: Int get() = (pool as java.util.concurrent.ThreadPoolExecutor).activeCount
    /** Largest number of client bytes ever waiting for one upstream writer (backpressure check). */
    internal val peakQueued = java.util.concurrent.atomic.AtomicInteger()
    private fun took(f: Flow, c: ByteArray) {
        if (c.isEmpty()) return
        f.lastActive = System.nanoTime()
        /* before and after come from the one atomic subtract: two separate reads let arrivals in between hide the reopening */
        val q = f.queued.addAndGet(-c.size)
        /* the window was (nearly) shut and has reopened: tell the client, or it waits for its persist timer */
        if (TcpUtil.reopensWindow(q, c.size, upWindow(), 2 * MSS) && !f.dead) sendAck(f)
    }

    private fun key(cPort: Int, sIp: Int, sPort: Int): Long =
        (cPort.toLong() shl 48) or ((sIp.toLong() and MASK) shl 16) or sPort.toLong()

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
            ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
    private fun ip4(b: ByteArray, o: Int): Int = u32(b, o).toInt()

    /** a is after b in 32-bit sequence space */
    private fun seqGt(a: Long, b: Long): Boolean = TcpUtil.seqGt(a, b)

    inner class Flow(
        val k: Long,
        val cIp: ByteArray, val sIp: ByteArray,
        val cPort: Int, val sPort: Int,
        isn: Long, var rcvNxt: Long,
    ) {
        val toUp = LinkedBlockingQueue<ByteArray>()
        /** bytes accepted from the client that the upstream writer has not taken yet */
        val queued = java.util.concurrent.atomic.AtomicInteger()
        @Volatile var up: Socket? = null
        /** Window we advertise: what is left of one 16-bit window after the bytes the origin has not taken yet (backpressure). */
        fun advWindow(): Int { val w = upWindow(); return (w - queued.get()).coerceIn(0, w) }
        val lock = Object()
        @Volatile var sndNxt: Long = (isn + 1) and MASK
        @Volatile var sndUna: Long = (isn + 1) and MASK
        @Volatile var peerWnd: Int = 65535
        @Volatile var dead = false
        @Volatile var lastActive = System.nanoTime()
        val isn0 = isn
        /** the client's ISN + 1 as first seen: tells a retransmitted SYN from a new connection on the same 4-tuple */
        val clientSyn1 = rcvNxt
        @Volatile var clientFinSeen = false   /* written by the tun thread, read by the worker's linger loop */
        /** the client SYN sequence + 1: a SYN with another one is a new connection on the same ports */
        val synSeq = rcvNxt
        /** largest payload we may send this client (its MSS option, 536 without one) */
        @Volatile var mss = MSS
    }

    /** Entry from the tun loop; pkt is one full IPv4 packet with protocol TCP. */
    fun handle(pkt: ByteArray, n: Int, ihl: Int) {
        if (n < ihl + 20) return
        val total = u16(pkt, 2).coerceAtMost(n)
        val cPort = u16(pkt, ihl)
        val sPort = u16(pkt, ihl + 2)
        val seq = u32(pkt, ihl + 4)
        val ack = u32(pkt, ihl + 8)
        val off = ((pkt[ihl + 12].toInt() and 0xF0) shr 4) * 4
        val flags = pkt[ihl + 13].toInt() and 0xFF
        val wnd = u16(pkt, ihl + 14)
        if (!PacketGuard.tcpOk(pkt, ihl, total - ihl, total - ihl)) return
        val dataStart = ihl + off
        val dataLen = total - dataStart
        val sIpI = ip4(pkt, 16)
        val k = key(cPort, sIpI, sPort)
        var f = flows[k]
        if (f != null && flags and F_SYN != 0 && flags and F_ACK == 0 && flags and (F_FIN or F_RST) == 0 && ((seq + 1) and MASK) != f.clientSyn1) {   /* SYN+FIN and SYN+RST are not connection attempts: they must not end a live flow */
            /* new ISN on a 4-tuple that still has a flow (port reused): the old flow is over, answering with its SYN-ACK made the client reset the new connection */
            kill(f); f = null
        }

        if (flags and F_RST != 0) {
            /* only an RST inside the receive window counts: a late one from an earlier connection on the same ports must not kill this one */
            if (f != null && TcpUtil.rstInWindow(seq, f.rcvNxt, upWindow().toLong())) { logD("tcp flow ${f.sPort} client RST"); kill(f) }   /* the flow's window, not the 64 KiB constant: at a 96 MiB heap it is 24576, and an RST beyond it is stale */
            return
        }
        if (flags and F_SYN != 0 && flags and F_FIN != 0) return   /* SYN+FIN is not a connection attempt */
        if (flags and F_SYN != 0 && flags and F_ACK == 0) {
            if (f != null && f.synSeq != ((seq + 1) and MASK)) { kill(f); f = null }   /* the client reused the ports: the old connection is gone, answering for it would ack the wrong SYN */
            if (f == null && sPort == 853 && !strictPrivateDns()) {
                // DNS-over-TLS (automatic mode): refuse at once so Android's private-DNS probe falls back to plain DNS
                val fl = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, 0, 0)
                sendSeg(fl, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0)
                return
            }
            if (f == null && DohBlock.observeSyn(sIpI, sPort)) {
                // well-known DoH address: refuse at once so the browser falls back to the system DNS (the relay)
                val fl = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, 0, 0)
                sendSeg(fl, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0)
                return
            }
            if (f == null && sPort == 53 && dnsResolver != null && flows.values.count { it.sPort == 53 } >= maxDnsFlows) {
                val fl = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, 0, 0)
                sendSeg(fl, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0)
                return
            }
            if (f == null && !PacketGuard.admitFlow(flows.size, flowLimit())) {
                // flow table full (SYN flood or runaway app): refuse instead of growing threads without bound
                val fl = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, 0, 0)
                sendSeg(fl, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0)
                return
            }
            if (f == null) {
                val isn = isnSource()
                f = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, isn, (seq + 1) and MASK)
                f.mss = TcpUtil.sendMss(TcpUtil.mssOption(pkt, ihl + 20, off - 20), MSS)
                flows[k] = f
                logI("tcp SYN " + java.net.InetAddress.getByAddress(f.sIp).hostAddress + ":" + sPort)
                val nf = f   /* a val for the closure: f is reassigned above */
                try { pool.execute { worker(nf) } } catch (e: OutOfMemoryError) {
                    /* no thread for this flow: refuse it with a RST, never end the tun loop */
                    if (!com.ytfocus.app.proxy.isThreadStartFailure(e)) throw e
                    flows.remove(k, nf); sendSeg(nf, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0); return
                } catch (e: java.util.concurrent.RejectedExecutionException) {
                    /* MAX_FLOWS workers are still running (some of removed flows): refuse this flow like a full flow table */
                    flows.remove(k, nf); sendSeg(nf, 0, (seq + 1) and MASK, F_RST or F_ACK, EMPTY, 0, 0); return
                }
            }
            sendSeg(f, f.isn0, f.rcvNxt, F_SYN or F_ACK, EMPTY, 0, 0, withMss = true)
            return
        }
        if (f == null) {
            // unknown flow: reset it
            val rSeq = if (flags and F_ACK != 0) ack else 0L
            val rAck = (seq + dataLen + (if (flags and F_FIN != 0) 1 else 0)) and MASK
            val fl = Flow(k, pkt.copyOfRange(12, 16), pkt.copyOfRange(16, 20), cPort, sPort, 0, 0)
            sendSeg(fl, rSeq, rAck, F_RST or (if (flags and F_ACK != 0) 0 else F_ACK), EMPTY, 0, 0)
            return
        }
        if (f.dead) return
        if (flags and F_ACK == 0) return   /* every segment of an established connection carries ACK; one without is not forwarded */

        synchronized(f.lock) {
            /* an ACK for bytes we never sent says nothing about the window either */
            if (!seqGt(ack, f.sndNxt)) {
                f.peerWnd = wnd
                if (seqGt(ack, f.sndUna)) f.sndUna = ack
            }
            f.lock.notifyAll()
        }

        var payloadOff = dataStart
        var len = dataLen
        var s = seq
        if (len > 0 && !seqGt(s, f.rcvNxt) && s != f.rcvNxt) {
            // trim already-received overlap
            val overlap = ((f.rcvNxt - s) and MASK).toInt()
            if (overlap >= len) {
                /* all data already taken: a FIN riding on this re-sent segment still counts (sender re-segmented), else the origin never sees EOF */
                if (flags and F_FIN != 0 && ((s + len) and MASK) == f.rcvNxt && !f.clientFinSeen) { len = 0; s = f.rcvNxt }
                else { sendAck(f); return }
            } else { payloadOff += overlap; len -= overlap; s = f.rcvNxt }
        }
        if (len > 0) {
            if (s == f.rcvNxt && f.clientFinSeen) {
                /* the client already closed its direction: more data from it is a protocol violation */
                sendRst(f)
                kill(f)
                return
            }
            if (s == f.rcvNxt && f.queued.get() + len > upWindow()) {
                /* the client ignored the window we advertised: drop the segment, it will retransmit when the window reopens */
                sendAck(f)
                return
            }
            if (s == f.rcvNxt) {
                f.rcvNxt = (f.rcvNxt + len) and MASK
                val q = f.queued.addAndGet(len)
                while (true) { val pk = peakQueued.get(); if (q <= pk || peakQueued.compareAndSet(pk, q)) break }
                f.toUp.put(pkt.copyOfRange(payloadOff, payloadOff + len))
                sendAck(f)
            } else {
                sendAck(f) // gap: dup ack, client retransmits
                return
            }
        }
        if (flags and F_FIN != 0 && ((s + len) and MASK) == f.rcvNxt && !f.clientFinSeen) {
            f.clientFinSeen = true
            f.rcvNxt = (f.rcvNxt + 1) and MASK
            f.toUp.put(EMPTY)
            sendAck(f)
        } else if (flags and F_FIN != 0 && f.clientFinSeen && dataLen == 0 && ((seq + 1) and MASK) == f.rcvNxt) {
            sendAck(f)   /* the FIN again (our ACK may not have been seen): acknowledge it again */
        }
    }

    private fun kill(f: Flow) {
        f.dead = true
        flows.remove(f.k, f)   /* only our own entry: a late worker of an old flow must not unlink a new flow that reuses the same 4-tuple */
        try { f.up?.close() } catch (_: Exception) {}   /* the worker is blocked reading the origin: closing it is what frees the thread and the socket */
        f.toUp.offer(EMPTY)
        synchronized(f.lock) { f.lock.notifyAll() }
    }

    /** seq and ack are read inside the output lock too: read outside it, the writer thread could write an ack number older than one the handler already sent, and a client ignores an ACK older than its snd.una together with its window update. */
    /** An RST with seq and ack read under the output lock like sendAck: read before it, a segment the data writer sent meanwhile leaves the RST one segment short and the client ignores it (out of its window). */
    private fun sendRst(f: Flow) = synchronized(output) { sendSegBody(f, f.sndNxt, f.rcvNxt, F_RST or F_ACK, EMPTY, 0, 0, false) }

    private fun sendAck(f: Flow) = synchronized(output) { sendSegBody(f, f.sndNxt, f.rcvNxt, F_ACK, EMPTY, 0, 0, false) }

    /** One lock for "read the window, build, write": two threads (the client handler and the upstream writer's reopen ack) must not write a stale window after a newer one. */
    private fun sendSeg(
        f: Flow, seq: Long, ack: Long, flags: Int, data: ByteArray, off: Int, len: Int,
        withMss: Boolean = false,
    ) = synchronized(output) { sendSegBody(f, seq, ack, flags, data, off, len, withMss) }

    /** Test seam: runs right after the window is read into the packet and before it is written. No-op in production (null). */
    @Volatile internal var testHookAfterWindowRead: (() -> Unit)? = null

    private fun sendSegBody(
        f: Flow, seq: Long, ack: Long, flags: Int, data: ByteArray, off: Int, len: Int,
        withMss: Boolean,
    ) {
        val tcpLen = 20 + (if (withMss) 4 else 0)
        val total = 20 + tcpLen + len
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        put16(p, 6, 0x4000)
        p[8] = 64
        p[9] = 6
        // reply: source = server, destination = client
        System.arraycopy(f.sIp, 0, p, 12, 4)
        System.arraycopy(f.cIp, 0, p, 16, 4)
        put16(p, 10, csum(p, 0, 20, 0))
        put16(p, 20, f.sPort)
        put16(p, 22, f.cPort)
        put32(p, 24, seq)
        put32(p, 28, ack)
        p[32] = ((tcpLen / 4) shl 4).toByte()
        p[33] = flags.toByte()
        put16(p, 34, f.advWindow())
        testHookAfterWindowRead?.invoke()
        if (withMss) {
            p[40] = 2; p[41] = 4; put16(p, 42, MSS)
        }
        if (len > 0) System.arraycopy(data, off, p, 20 + tcpLen, len)
        // TCP checksum with pseudo header
        var pseudo = 0L
        for (i in 0..3 step 2) {
            pseudo += u16(p, 12 + i)
            pseudo += u16(p, 16 + i)
        }
        pseudo += 6 + (tcpLen + len)
        put16(p, 36, csum(p, 20, tcpLen + len, pseudo))
        try { synchronized(output) { output.write(p) } } catch (_: Exception) { f.dead = true }
    }

    private fun put16(b: ByteArray, o: Int, v: Int) {
        b[o] = (v shr 8).toByte(); b[o + 1] = v.toByte()
    }
    private fun put32(b: ByteArray, o: Int, v: Long) {
        b[o] = (v shr 24).toByte(); b[o + 1] = (v shr 16).toByte(); b[o + 2] = (v shr 8).toByte(); b[o + 3] = v.toByte()
    }
    private fun csum(b: ByteArray, off: Int, len: Int, init: Long): Int = TcpUtil.csum(b, off, len, init)

    /* ---------------- per-flow worker ---------------- */

    private fun worker(f: Flow) {
        var up: Socket? = null
        try {
            if (f.sPort == 53 && dnsResolver != null) { dnsFlow(f); return }
            // 1. collect the first flight (ClientHello) to learn the SNI
            val first = java.io.ByteArrayOutputStream()
            val deadline = System.currentTimeMillis() + 10_000
            var sni: String? = null
            var clientClosed = false
            while (System.currentTimeMillis() < deadline && !f.dead) {
                val chunk = (f.toUp.poll(200, TimeUnit.MILLISECONDS) ?: continue).also { took(f, it) }
                if (chunk.isEmpty()) { clientClosed = true; break }
                first.write(chunk)
                val b = first.toByteArray()
                if (b.isNotEmpty() && b[0].toInt() != 0x16) break // not TLS
                val hs = assembleHandshake(b)
                if (hs != null) {
                    sni = parseSni(hs)
                    val unk0 = EchWatch.unknownCount
                    if (EchWatch.observe(TcpUtil.hasEch(hs), sni, runCatching { isYtIp(ip4(f.sIp, 0)) }.getOrDefault(false), runCatching { isKnownOtherIp(ip4(f.sIp, 0)) }.getOrDefault(false)))
                        logI("ECH hello to YouTube IP with outer sni=" + sni + " count=" + EchWatch.count)
                    if (EchWatch.unknownCount != unk0) logI("ECH hello to an unknown address with outer sni=" + sni + " unknown=" + EchWatch.unknownCount)
                    break
                }
                if (b.size > firstFlight()) break
            }
            val firstBytes = first.toByteArray()
            logI("tcp flow " + f.sPort + " first=" + firstBytes.size + "B sni=" + sni + " hex=" + firstBytes.take(12).joinToString("") { "%02x".format(it) })
            if (sni != null) runCatching { onSni(sni, ip4(f.sIp, 0)) }
            if (f.dead || (clientClosed && firstBytes.isEmpty())) return

            // 2. open the upstream leg
            val s = Socket()
            up = s
            f.up = s
            if (f.dead) { try { s.close() } catch (_: Exception) {}; return }   /* kill() ran before f.up was set */
            s.tcpNoDelay = true
            if (FlowRoute.of(sni, runCatching { isMitmHost(sni ?: "") }.getOrDefault(true)) == FlowRoute.PROXY) {
                val reply = TcpUtil.proxyConnect(s, proxyPort(), sni!!, f.sPort)
                logI("tcp flow " + sni + " proxy replied: " + reply)
                if (reply == null || !reply.startsWith("HTTP/1.1 200")) { sendFinAndRst(f, "proxy-connect-refused"); return }
            } else {
                protect(s)
                val ipStr = InetAddress.getByAddress(f.sIp).hostAddress
                s.connect(InetSocketAddress(ipStr, f.sPort), 10_000)
            }
            val out = s.getOutputStream()
            if (firstBytes.isNotEmpty()) { out.write(firstBytes); out.flush() }
            /* the client already half-closed while the first flight was collected: that FIN was consumed there, the pump below would never see it, so pass it on now */
            if (clientClosed) { try { s.shutdownOutput() } catch (_: Exception) {} }

            // 3. pump client -> upstream on this thread's helper, upstream -> client here
            /* a write to an origin that stopped reading blocks for ever (no write timeout): the watchdog closes the origin socket, the catch below resets the flow. Same guard as Tunnel, MitmSession, Http1, PlainRelay. */
            val upOut = com.ytfocus.app.proxy.StallGuardOut(out, upStallMs) { try { s.close() } catch (_: Exception) {} }
            val pumpUp = Thread({
                com.ytfocus.app.proxy.Watch.add(upOut)
                try {
                    while (!f.dead) {
                        val c = (f.toUp.poll(500, TimeUnit.MILLISECONDS) ?: continue).also { took(f, it) }
                        if (c.isEmpty()) { try { s.shutdownOutput() } catch (_: Exception) {}; break }
                        upOut.write(c); upOut.flush()
                        f.lastActive = System.nanoTime()   /* a write that completed is activity; a write that never completes no longer looks like one */
                    }
                } catch (_: OutOfMemoryError) { try { if (!f.dead) sendFinAndRst(f) else kill(f) } catch (_: Throwable) {}; try { s.close() } catch (_: Exception) {}   /* heap OOM in the upload pump: end this flow only */
                } catch (e: Exception) { if (!f.dead) sendFinAndRst(f, "upload-write-failed:" + e.javaClass.simpleName) else kill(f); try { s.close() } catch (_: Exception) {} }   /* write to a reset origin: the client must hear about it (was a silent kill, the client hung) */
                finally { com.ytfocus.app.proxy.Watch.remove(upOut) }
            }, "ytf-tcp-up").apply { isDaemon = true; try { start() } catch (e: OutOfMemoryError) { if (!com.ytfocus.app.proxy.isThreadStartFailure(e)) throw e; throw java.io.IOException("no thread for the upload pump") } }   /* an IOException ends this flow with a RST (the catch below) */

            val inp = s.getInputStream()
            val buf = ByteArray(readBuffer())
            s.soTimeout = 1000
            while (!f.dead) {
                val r = try { inp.read(buf) } catch (_: java.net.SocketTimeoutException) {
                    /* silent both ways for idleKillMs: a half-open peer; free the flow slot like the proxy tunnel did */
                    if ((System.nanoTime() - f.lastActive) / 1_000_000 >= IdlePolicy.limitMs(sni, idleKillMs, idleKillOtherMs)) { sendFinAndRst(f, "idle"); return }
                    continue
                }
                if (r == -1) { logD("tcp flow ${f.sPort} upstream EOF, FIN to client"); break }
                f.lastActive = System.nanoTime()
                if (!sendData(f, buf, r)) return
            }
            // upstream closed: FIN to client
            if (!f.dead) {
                val finSeq = f.sndNxt
                f.sndNxt = (finSeq + 1) and MASK
                sendSeg(f, finSeq, f.rcvNxt, F_FIN or F_ACK, EMPTY, 0, 0)
            }
            /* keep answering the client until it has closed its side and acked our FIN; give up 2 s after the FIN, the join below counts inside that time */
            val until = System.currentTimeMillis() + 2_000
            pumpUp.join(2_000)
            while (!f.dead && System.currentTimeMillis() < until && !(f.clientFinSeen && f.sndUna == f.sndNxt)) Thread.sleep(10)
        } catch (e: Exception) {
            logD("tcp flow ${f.sPort} ended: ${e.javaClass.simpleName} ${e.message}")
            if (!f.dead) sendFinAndRst(f, "upstream-read-failed:" + e.javaClass.simpleName)
        } catch (e: OutOfMemoryError) {
            /* heap exhausted in this flow: an uncaught Error on a pool thread ends the app process; reset this one flow and keep the tun loop up */
            logD("tcp flow ${f.sPort} out of memory, reset")
            try { if (!f.dead) sendFinAndRst(f, "out-of-memory") } catch (_: Throwable) {}
        } finally {
            try { up?.close() } catch (_: Exception) {}
            f.dead = true
            flows.remove(f.k, f)   /* only our own entry: a late worker of an old flow must not unlink a new flow that reuses the same 4-tuple */
        }
    }

    /** DNS over TCP: framed queries are answered one by one, in order, on this thread. */
    private fun dnsFlow(f: Flow) {
        val framer = DnsTcpFramer(DNS_QUERY_MAX)
        while (!f.dead) {
            val chunk = f.toUp.poll(200, TimeUnit.MILLISECONDS)
            if (chunk == null) {
                if ((System.nanoTime() - f.lastActive) / 1_000_000 >= dnsTcpIdleMs) { sendFinAndRst(f, "dns-idle"); return }
                continue
            }
            took(f, chunk)
            if (chunk.isEmpty()) break   // client closed its side
            f.lastActive = System.nanoTime()
            val msgs = framer.feed(chunk, 0, chunk.size)
            for (m in msgs) {
                if (f.dead) return   /* a killed flow must not start another resolve (each can take seconds) */
                val r = DnsTcpAnswer.answer(m, privateDnsHost, dnsResolver) ?: continue
                val fr = DnsUtil.frame(r)
                if (!sendData(f, fr, fr.size)) return
            }
            if (framer.bad) { sendFinAndRst(f, "dns-framing"); return }
        }
        if (!f.dead) {
            val finSeq = f.sndNxt
            f.sndNxt = (finSeq + 1) and MASK
            sendSeg(f, finSeq, f.rcvNxt, F_FIN or F_ACK, EMPTY, 0, 0)
        }
        val until = System.currentTimeMillis() + 2_000
        while (!f.dead && System.currentTimeMillis() < until && !(f.clientFinSeen && f.sndUna == f.sndNxt)) Thread.sleep(10)
    }

    /** [why] is a fixed reason code (no host, no text from the network): logged on debug builds only, so a reset has a cause in logcat. */
    private fun sendFinAndRst(f: Flow, why: String = "other") {
        logD("tcp flow ${f.sPort} reset by bridge: $why")
        sendRst(f)
        kill(f)
    }

    /** A write to the origin that makes no progress this long ends the flow (a Socket write has no timeout). Same limit as Tunnel.IDLE_MS. */
    @Volatile internal var upStallMs = 300_000L

    /** A flow with no bytes in either direction for this long is reset. */
    @Volatile internal var idleKillMs = 300_000
    /** Silent limit for flows that are not YouTube names (websocket, long poll without ping). */
    @Volatile internal var idleKillOtherMs = 30 * 60_000

    /** How long a shut client window may stall a flow before it is reset: as long as an idle flow (a paused player must resume after a long pause, 45 s must not kill it). */
    @Volatile internal var zeroWindowKillMs = 300_000

    /** Send upstream bytes to the client, respecting its window. */
    private fun sendData(f: Flow, buf: ByteArray, len: Int): Boolean {
        var o = 0
        while (o < len) {
            val want = minOf(f.mss, len - o)
            var seg = want   /* shrinks to TcpUtil.fitLen when the window holds only part of a segment */
            synchronized(f.lock) {
                val stallStart = System.nanoTime()   /* a time, not a count of wake-ups: every ACK that arrives wakes this wait */
                while (!f.dead) {
                    val inFlight = ((f.sndNxt - f.sndUna) and MASK)
                    val win = f.peerWnd.toLong()
                    /* a window of at least half a segment gets a smaller segment (not a wait for the 5 min kill); zero or a sliver sends nothing: no 1-byte flood, the window update wakes this wait */
                    val fit = TcpUtil.fitLen(want, win, inFlight)
                    if (fit > 0) { seg = fit; break }
                    f.lock.wait(200)
                    /* wall clock, not 200 ms per wake-up: every ACK-flagged packet of the client notifies this lock */
                    if (ZeroWindow.expired(stallStart, System.nanoTime(), zeroWindowKillMs.toLong())) { sendFinAndRst(f, "zero-window-limit") }   /* tell the client; a silent kill left a half-open connection that answered RST only on resume */
                }
            }
            if (f.dead) return false
            /* advance sndNxt BEFORE the segment leaves: its ACK can come back before this thread runs the next line,
               and handle() ignores an ACK beyond sndNxt (which left the window shut until the 200 ms wait expired) */
            val segSeq = f.sndNxt
            f.sndNxt = (segSeq + seg) and MASK
            synchronized(output) { sendSegBody(f, segSeq, f.rcvNxt, F_ACK or F_PSH, buf, o, seg, false) }   /* rcvNxt read under the lock: see sendAck */
            o += seg
        }
        return true
    }

    private fun assembleHandshake(b: ByteArray): ByteArray? = TcpUtil.assembleHandshake(b)
    private fun parseSni(b: ByteArray): String? = TcpUtil.parseSni(b)

    /** The default network changed: every flow's upstream socket belongs to the old network. Reset them all so the browser reconnects at once. */
    fun resetFlows() { for (f in flows.values.toList()) runCatching { sendFinAndRst(f) } }

    fun shutdown() {
        flows.values.forEach { kill(it) }
        pool.shutdownNow()
    }
}
