package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * TcpBridge driven as the tun loop drives it: raw IPv4/TCP packets in through handle(), packets out through an
 * OutputStream. Upstream is a real local socket (non-TLS first bytes make the bridge connect straight to the
 * destination IP, here 127.0.0.1), so the whole flow machinery runs without Android.
 */
class TcpBridgeCoreTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val M = 0xFFFFFFFFL
    private class P(val sPort: Int, val dPort: Int, val seq: Long, val ack: Long, val flags: Int, val win: Int, val data: ByteArray, val total: Int, val hdrLen: Int, val opts: ByteArray) {
        val syn get() = flags and 2 != 0; val fin get() = flags and 1 != 0; val rst get() = flags and 4 != 0; val hasAck get() = flags and 0x10 != 0
    }
    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<P>(); @Volatile var maxTotal = 0; @Volatile var maxPayload = 0
        var count = java.util.concurrent.atomic.AtomicInteger()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            val p = b.copyOfRange(off, off + len); val ihl = (p[0].toInt() and 0xF) * 4
            val u16 = { o: Int -> ((p[o].toInt() and 0xFF) shl 8) or (p[o + 1].toInt() and 0xFF) }
            val u32 = { o: Int -> (u16(o).toLong() shl 16) or u16(o + 2).toLong() }
            val doff = ((p[ihl + 12].toInt() and 0xF0) shr 4) * 4; val total = u16(2)
            val pk = P(u16(ihl), u16(ihl + 2), u32(ihl + 4), u32(ihl + 8), p[ihl + 13].toInt() and 0xFF, u16(ihl + 14), p.copyOfRange(ihl + doff, total), total, doff, p.copyOfRange(ihl + 20, ihl + doff))
            maxTotal = maxOf(maxTotal, total); maxPayload = maxOf(maxPayload, pk.data.size); count.incrementAndGet()
            q.add(pk)
        }
        fun next(ms: Long = 3000, pred: (P) -> Boolean): P? {
            val end = System.currentTimeMillis() + ms
            while (true) { val left = end - System.currentTimeMillis(); if (left <= 0) return null; val p = q.poll(left, TimeUnit.MILLISECONDS) ?: return null; if (pred(p)) return p }
        }
    }

    private val wire = Wire()
    private val blog = java.util.concurrent.ConcurrentLinkedQueue<String>()
    private lateinit var bridge: TcpBridge
    private val servers = mutableListOf<ServerSocket>()
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)

    @Before fun up() { bridge = TcpBridge({ }, wire, 1 /* proxy port unused: non-TLS flows go direct */); bridge.testLog = { blog.add(it) } }
    @After fun down() { bridge.shutdown(); servers.forEach { try { it.close() } catch (_: Exception) {} } }

    /** Local upstream: records everything it receives; optionally answers. */
    private inner class Srv(val onConn: (Socket, Srv) -> Unit) {
        val ss = ServerSocket(0, 600, InetAddress.getByName("127.0.0.1")).also { servers.add(it) }
        val port = ss.localPort
        val got = ByteArrayOutputStream(); val eof = CountDownLatch(1); val conns = java.util.concurrent.atomic.AtomicInteger()
        init { thread(isDaemon = true) { try { while (true) { val c = ss.accept(); conns.incrementAndGet(); thread(isDaemon = true) { try { onConn(c, this) } catch (e: Exception) { println("srv handler: $e") } } } } catch (_: Exception) {} } }
        fun drain(c: Socket) { val b = ByteArray(65536); val i = c.getInputStream(); while (true) { val r = i.read(b); if (r < 0) break; synchronized(got) { got.write(b, 0, r) } }; eof.countDown() }
        fun received(): ByteArray = synchronized(got) { got.toByteArray() }
    }

    private inner class C(val cPort: Int, val port: Int, var isn: Long = 1000L) {
        var sndNxt = isn; var rcvNxt = 0L; var serverIsn = 0L
        fun pkt(flags: Int, seq: Long, ack: Long, data: ByteArray = ByteArray(0), mss: Int = 0, dstIp: ByteArray = sIp, dPort: Int = port): ByteArray {
            val tl = 20 + (if (mss > 0) 4 else 0); val total = 20 + tl + data.size; val p = ByteArray(total)
            p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 6
            System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(dstIp, 0, p, 16, 4)
            p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (dPort shr 8).toByte(); p[23] = dPort.toByte()
            for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
            p[32] = ((tl / 4) shl 4).toByte(); p[33] = flags.toByte(); p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
            if (mss > 0) { p[40] = 2; p[41] = 4; p[42] = (mss shr 8).toByte(); p[43] = mss.toByte() }
            System.arraycopy(data, 0, p, 20 + tl, data.size); return p
        }
        fun send(p: ByteArray) = bridge.handle(p, p.size, 20)
        fun syn(mss: Int = 1460): P? {
            send(pkt(0x02, isn, 0, mss = mss))
            val sa = wire.next { it.dPort == cPort && it.syn && it.hasAck } ?: return null
            serverIsn = sa.seq; rcvNxt = (sa.seq + 1) and M; sndNxt = (isn + 1) and M
            send(pkt(0x10, sndNxt, rcvNxt)); return sa
        }
        fun data(d: ByteArray, seq: Long = sndNxt, advance: Boolean = true) { send(pkt(0x18, seq, rcvNxt, d)); if (advance) sndNxt = (sndNxt + d.size) and M }
        fun fin() { send(pkt(0x11, sndNxt, rcvNxt)); sndNxt = (sndNxt + 1) and M }
        fun ackFor(p: P) = wire.next { it.dPort == cPort && it.hasAck && !it.syn && it.data.isEmpty() && !it.rst }
        /** background receiver: acks everything like a real stack, returns what arrived in order */
        fun autoAck(): Receiver = Receiver(this)
    }
    private inner class Receiver(val c: C) {
        val got = ByteArrayOutputStream(); @Volatile var fin = false; @Volatile var outOfOrder = 0
        @Volatile var lastAck = -1L; @Volatile var lastWin = 65535; @Volatile var rstSeen = false
        /** ACK packets seen: one protocol round per probe, counted instead of timed. */
        @Volatile var acks = 0
        /** One protocol round: waits until an ACK moves the ack number or the window, at most [ms] as a guard against a
            bridge that has gone silent. False means the round changed nothing, which is what the caller counts as a stall. */
        fun awaitProgress(beforeAck: Long, beforeWin: Int, ms: Long = 100): Boolean {
            /* compared against the same atomic the caller reads its (ack, win) from: against the loose volatiles a round returned "progress" at once whenever they disagreed with the caller's pair, which burned all 400 rounds of a stall in 0 ms while the bridge's first ACK was still in flight */
            val before = (beforeAck shl 16) or (beforeWin.toLong() and 0xFFFF)
            val end = System.currentTimeMillis() + ms
            while (System.currentTimeMillis() < end) { if (ackWin.get() != before) return true; Thread.sleep(1) }
            return ackWin.get() != before
        }
        /** (ack shl 16) | win of the newest ACK packet as ONE atomic: the sender's flow control must read the pair from the same packet. Two volatiles tear under load (a stale-high win with a fresh ack inflates the room by what the bridge queued in between), the client then sends past the advertised window, the bridge drops the extra segments like any stack and dup-acks them, and this client never retransmits: the lost bytes freeze inflight at a full window for ever.
            Seeded with the connection state right after the handshake (snd.una = the client's snd.nxt, a full window), not with a sentinel: a sentinel of -1 decodes to ack = 0xFFFFFFFF, so the client computes in-flight = snd.nxt + 1 and burns its phantom window one byte per byte. It ran out after exactly 64,533 bytes, before the first ACK of a loaded runner was processed, and the case then failed as a stall that never happened (sent=64533 of 8388608, acks=0, 448 rounds in 0 ms). */
        val ackWin = java.util.concurrent.atomic.AtomicLong((c.sndNxt shl 16) or 65535L)
        private val t = thread(isDaemon = true) {
            while (true) {
                val p = wire.q.poll(200, TimeUnit.MILLISECONDS) ?: if (stop) break else continue
                if (p.dPort != c.cPort) continue
                if (p.rst) { rstSeen = true; continue }
                if (p.hasAck) { lastAck = p.ack; lastWin = p.win; ackWin.set((p.ack shl 16) or (p.win.toLong() and 0xFFFF)); acks++ }
                if (p.data.isNotEmpty() || p.fin) {
                    if (p.seq != c.rcvNxt) { outOfOrder++; continue }
                    synchronized(got) { got.write(p.data) }; total.addAndGet(p.data.size.toLong())
                    c.rcvNxt = (c.rcvNxt + p.data.size + (if (p.fin) 1 else 0)) and M
                    if (p.fin) fin = true
                    c.send(c.pkt(0x10, c.sndNxt, c.rcvNxt))
                }
            }
        }
        @Volatile var stop = false
        val total = java.util.concurrent.atomic.AtomicLong()
        fun bytes(): ByteArray = synchronized(got) { got.toByteArray() }
        fun waitFor(n: Int, ms: Long = 20_000): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (total.get() >= n) return true; Thread.sleep(5) }; return false }
        fun close() { stop = true; t.join(2000) }
    }
    private fun pattern(n: Int, salt: Int = 0) = ByteArray(n) { ((it * 31 + salt) and 0x7F or 0x20).toByte() }   // never 0x16 first byte

    // ---------------------------------------------------------------- baseline behaviour

    @Test fun handshakeAdvertisesMss1400AndEchoesDataBothWays() {
        val srv = Srv { c, s -> val i = c.getInputStream(); val b = ByteArray(6); var n = 0; while (n < 6) { val r = i.read(b, n, 6 - n); if (r < 0) break; n += r }; synchronized(s.got) { s.got.write(b) }; c.getOutputStream().write("world!".toByteArray()); c.getOutputStream().flush(); Thread.sleep(500) }
        val c = C(40001, srv.port)
        val sa = c.syn()!!
        assertEquals("SYN-ACK acks ISN+1", (c.isn + 1) and M, sa.ack)
        assertEquals("one MSS option, 1400", listOf(2, 4, 0x05, 0x78), sa.opts.take(4).map { it.toInt() and 0xFF })
        c.data("hello\n".toByteArray())
        val ack = wire.next { it.dPort == 40001 && it.hasAck && it.data.isEmpty() && !it.syn }!!
        assertEquals("data is acked", (c.isn + 1 + 6) and M, ack.ack)
        val down = wire.next { it.dPort == 40001 && it.data.isNotEmpty() }!!
        assertEquals("world!", String(down.data)); assertEquals("downstream starts at server ISN+1", (c.serverIsn + 1) and M, down.seq)
        assertEquals("hello\n", String(srv.received()))
    }
    @Test fun outOfOrderDuplicateAndOverlappingSegmentsReachUpstreamExactlyOnceInOrder() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40002, srv.port); c.syn()!!
        val base = (c.isn + 1) and M
        c.data("BBBB".toByteArray(), seq = (base + 4) and M, advance = false)       // gap: must be dup-acked, not delivered
        val dup = wire.next { it.dPort == 40002 && it.hasAck && it.data.isEmpty() && !it.syn }!!
        assertEquals("dup ack still asks for the first missing byte", base, dup.ack)
        c.data("AAAA".toByteArray(), seq = base, advance = false)
        assertEquals((base + 4) and M, wire.next { it.ack == ((base + 4) and M) }!!.ack)
        c.data("BBBB".toByteArray(), seq = (base + 4) and M, advance = false)       // the retransmit
        assertEquals((base + 8) and M, wire.next { it.ack == ((base + 8) and M) }!!.ack)
        c.data("AAAA".toByteArray(), seq = base, advance = false)                   // pure duplicate
        assertEquals("a duplicate is acked with the current edge", (base + 8) and M, wire.next { it.hasAck && it.data.isEmpty() }!!.ack)
        c.data("BBCC".toByteArray(), seq = (base + 6) and M, advance = false)       // overlaps 2 old bytes, 2 new
        assertEquals((base + 10) and M, wire.next { it.ack == ((base + 10) and M) }!!.ack)
        c.sndNxt = (base + 10) and M; c.fin()
        assertTrue("upstream saw EOF", srv.eof.await(3, TimeUnit.SECONDS))
        assertEquals("AAAABBBBCC", String(srv.received()))
    }
    @Test fun clientRstRemovesTheFlowAndAnUnknownFlowGetsAnRstWithMatchingNumbers() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40003, srv.port); c.syn()!!
        assertEquals(1, bridge.activeFlows)
        c.send(c.pkt(0x04, c.sndNxt, 0))
        val t0 = System.currentTimeMillis(); while (bridge.activeFlows > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(2000)) Thread.sleep(10)
        assertEquals("RST kills the flow", 0, bridge.activeFlows)
        val stray = C(40004, srv.port)
        stray.send(stray.pkt(0x18, 5000, 7777, "x".toByteArray()))
        val r = wire.next { it.dPort == 40004 }!!
        assertTrue("RST", r.rst); assertEquals("RST seq = the ack the stray carried", 7777L, r.seq)
        stray.send(stray.pkt(0x02 or 0x00, 100, 0)); stray.send(stray.pkt(0x10, 101, 0))   // a bare ACK for a flow we never saw after RST
        assertEquals(1, bridge.activeFlows.coerceAtMost(1))
    }
    @Test fun finThenDataIsNotForwardedAndTheDownstreamHalfStaysOpen() {
        val srv = Srv { c, s -> s.drain(c); c.getOutputStream().write("reply".toByteArray()); c.getOutputStream().flush(); Thread.sleep(300) }
        val c = C(40005, srv.port); c.syn()!!
        val rx = c.autoAck()
        c.data("one".toByteArray()); c.fin()
        assertTrue("upstream saw EOF after exactly the data before the FIN", srv.eof.await(3, TimeUnit.SECONDS))
        assertTrue("server's answer after the client half-closed still arrives", rx.waitFor(5, 4000))
        assertEquals("reply", String(rx.bytes()).take(5))
        assertEquals("data after FIN never reaches the origin", "one", String(srv.received())); rx.close()
    }

    // ---------------------------------------------------------------- limits

    @Test fun flowTableCapsAtMaxFlowsAndRefusesTheRestWithRst() {
        val cap = TcpBridge.MAX_FLOWS   /* ytf-thread2: 256 (was 512); the 88 extra SYNs stay */
        val srv = Srv { c, s -> s.drain(c) }
        var synack = 0; var rst = 0
        for (i in 0 until cap + 88) { val c = C(20000 + i, srv.port); c.send(c.pkt(0x02, 1, 0, mss = 1460)) }
        pollUntil(10_000) { while (true) { val p = wire.q.poll() ?: break; if (p.syn && p.hasAck) synack++ else if (p.rst) rst++ }; synack + rst >= cap + 88 }   /* test-reliability2: poll for the expected packets, not a fixed 300 ms */
        println("cap $cap: synack=$synack rst=$rst flows=${bridge.activeFlows}")
        assertEquals(cap, synack); assertEquals(88, rst); assertEquals(cap, bridge.activeFlows)
        val again = C(20000, srv.port); again.send(again.pkt(0x02, 1, 0, mss = 1460))
        assertTrue("a retransmitted SYN of an admitted flow is answered again, not refused", wire.next { it.dPort == 20000 && it.syn && it.hasAck } != null)
        assertEquals(cap, bridge.activeFlows)
    }
    /* ytf-thread2: the first SYN over the cap gets a RST at once (not silence), no SYN-ACK, and no flow is made for it */
    @Test fun theSynAfterTheLastFreeSlotIsAnsweredWithARstAtOnce() {
        val cap = TcpBridge.MAX_FLOWS
        val srv = Srv { c, s -> s.drain(c) }
        for (i in 0 until cap) { val c = C(20000 + i, srv.port); c.send(c.pkt(0x02, 1, 0, mss = 1460)) }
        assertTrue("table full", pollUntil(3000) { bridge.activeFlows == cap })
        while (wire.q.poll() != null) {}
        val extra = 40000
        val c = C(extra, srv.port); c.send(c.pkt(0x02, 1, 0, mss = 1460))
        val reply = wire.next(1000) { it.dPort == extra }
        assertNotNull("answered, not dropped", reply); assertTrue("a RST", reply!!.rst); assertFalse("no SYN-ACK", reply.syn)
        assertEquals(cap, bridge.activeFlows)
    }
    @Test fun synFloodOf2000PacketsKeepsThreadsBoundedAndRecoversAfterShutdown() {
        val srv = Srv { c, s -> s.drain(c) }
        val th0 = com.ytfocus.app.StableBaseline.threads(); val t0 = System.nanoTime()
        for (i in 0 until 2000) { val c = C(10000 + i, srv.port); c.send(c.pkt(0x02, 1, 0, mss = 1460)) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        var synack = 0; var rst = 0
        pollUntil(10_000) { while (true) { val p = wire.q.poll() ?: break; if (p.syn && p.hasAck) synack++ else if (p.rst) rst++ }; synack + rst >= 2000 }   /* test-reliability2: poll, not a fixed 200 ms */
        val th1 = Thread.activeCount()
        println("syn flood 2000: ${ms} ms, synack=$synack rst=$rst flows=${bridge.activeFlows}, threads $th0 -> $th1 (each flow = 1 worker thread)")
        val cap = TcpBridge.MAX_FLOWS
        assertEquals(cap, synack); assertEquals(2000 - cap, rst); assertTrue("flows ${bridge.activeFlows}", bridge.activeFlows <= cap)
        assertTrue("threads bounded by the cap: $th0 -> $th1", th1 - th0 <= cap + 48)
        bridge.shutdown()
        val e = System.currentTimeMillis(); while (Thread.activeCount() > th0 + 5 && System.currentTimeMillis() - e < com.ytfocus.app.Slow.ms(8000)) Thread.sleep(50)
        println("after shutdown: threads ${Thread.activeCount()} (before flood $th0), flows ${bridge.activeFlows}")
        assertEquals(0, bridge.activeFlows); assertTrue("worker threads released after shutdown: ${Thread.activeCount()} vs $th0", Thread.activeCount() <= th0 + 5)
    }
    @Test fun dnsOverTlsPortIsRefusedAtOnce() {
        val c = C(40006, 853); c.send(c.pkt(0x02, 1, 0, mss = 1460))
        val r = wire.next { it.dPort == 40006 }!!; assertTrue(r.rst); assertEquals(0, bridge.activeFlows)
    }

    // ---------------------------------------------------------------- sequence numbers and sizes

    @Test fun sequenceNumbersWrapAround2pow32InBothDirections() {
        bridge.isnSource = { 0xFFFFFFF0L }
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); c.getOutputStream().write(pattern(20000, 5)); c.getOutputStream().flush(); Thread.sleep(1500) }
        val c = C(40007, srv.port, isn = 0xFFFFFFFAL); c.syn()!!
        assertEquals(0xFFFFFFF0L, c.serverIsn); val rx = c.autoAck()
        val up = pattern(3000, 9)
        for (i in 0 until 3) c.data(up.copyOfRange(i * 1000, (i + 1) * 1000))
        assertTrue("client sequence wrapped", c.sndNxt < 100000)
        assertTrue("20000 bytes arrived across the server's wrap", rx.waitFor(20000, 10_000))
        assertArrayEquals(pattern(20000, 5), rx.bytes().copyOf(20000)); assertEquals(0, rx.outOfOrder)
        val t0 = System.currentTimeMillis(); while (srv.received().size < 3000 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(3000)) Thread.sleep(10)
        assertArrayEquals("upstream got the client bytes across the client's wrap", up, srv.received()); rx.close()
    }
    @Test fun clientMss1460NeverMakesTheBridgeSendOverTheMtu() {
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); c.getOutputStream().write(pattern(120_000, 3)); c.getOutputStream().flush(); Thread.sleep(2500) }
        val c = C(40008, srv.port); val sa = c.syn(mss = 1460)!!
        assertEquals("we answer 1400 whatever the client offered", 1400, ((sa.opts[2].toInt() and 0xFF) shl 8) or (sa.opts[3].toInt() and 0xFF))
        val rx = c.autoAck()
        c.data(pattern(1460, 1))                                                  // a full 1460-byte client segment is accepted whole
        assertTrue(rx.waitFor(120_000, 15_000)); rx.close()
        println("mss: max payload ${wire.maxPayload}, max IP packet ${wire.maxTotal} (tun MTU 1500)")
        assertEquals("full segments are exactly MSS 1400", 1400, wire.maxPayload); assertTrue("IP packet <= MTU", wire.maxTotal <= 1500)
        assertArrayEquals(pattern(1460, 1), srv.received().copyOf(1460))
    }

    // ---------------------------------------------------------------- speed

    @Test fun throughputThroughTheBridge() {
        val mb = 32; val n = mb * 1024 * 1024; val blk = pattern(65536, 2)
        val tStart = System.currentTimeMillis()   // the test rule kills the test at 120 s: the loops below must end, and report, before that
        /* the origin stays open until the upload has been counted: a fixed 3 s sleep closed it, and the bridge then ended the flow, under a slow upload */
        val upDone = java.util.concurrent.CountDownLatch(1)
        val srv = Srv { c, s ->
            Thread { s.drain(c) }.start()
            val o = c.getOutputStream(); var left = n; while (left > 0) { val k = minOf(left, blk.size); o.write(blk, 0, k); left -= k }; o.flush(); upDone.await(150, java.util.concurrent.TimeUnit.SECONDS)
        }
        val c = C(40009, srv.port); c.syn()!!
        val rx = c.autoAck(); val t0 = System.nanoTime()
        c.data(blk.copyOf(1400))                                                   // start the flow
        val okDown = rx.waitFor(n, 30_000)
        assertTrue("download completes: got ${rx.total.get()} of $n, outOfOrder=${rx.outOfOrder}, wirePkts=${wire.count.get()}, conns=${srv.conns.get()}, upGot=${srv.received().size}, flows=${bridge.activeFlows}, log=${blog.toList().takeLast(6)}", okDown)
        val downS = (System.nanoTime() - t0) / 1e9
        println("throughput down (server -> client, ${mb} MB, window 65535, immediate ACKs): %.1f MB/s".format(mb / downS))
        val t1 = System.nanoTime(); var sent = 0
        val upDeadline = tStart + com.ytfocus.app.Slow.ms(100_000)
        val prog = StringBuilder(); var segs = 0; var nextLog = System.currentTimeMillis() + 1000
        fun logUp() {
            val line = "t=${(System.nanoTime() - t1) / 1_000_000}ms sent=$sent segs=$segs lastAck=${rx.lastAck} lastWin=${rx.lastWin} inflight=${(c.sndNxt - rx.lastAck) and M} flows=${bridge.activeFlows} srvGot=${srv.received().size} queuedPeak=${bridge.peakQueued.get()}"
            prog.append(line).append('\n'); println("throughput up: $line")
        }
        while (sent < n && System.currentTimeMillis() < upDeadline) {
            if (System.currentTimeMillis() >= nextLog) { logUp(); nextLog += 1000 }
            /* obey the window we advertise: a segment that does not fit is dropped and never resent by this client, so ignoring it loses bytes (65800 of 32 MB) */
            val aw = rx.ackWin.get(); val room = (aw and 0xFFFF) - ((c.sndNxt - (aw shr 16)) and M)   // consistent (ack, win) from one packet: never a torn pair
            if (room >= 1) { val k = minOf(1400, n - sent, room.toInt()); c.data(blk.copyOf(k)); sent += k; segs++ } else Thread.sleep(1)
        }
        logUp()
        val t2 = System.currentTimeMillis(); val drainEnd = minOf(t2 + com.ytfocus.app.Slow.ms(60_000), tStart + com.ytfocus.app.Slow.ms(112_000))
        while (srv.received().size < n && System.currentTimeMillis() < drainEnd) Thread.sleep(5)
        val up = (System.nanoTime() - t1) / 1e9
        println("throughput up (client -> server, ${mb} MB, 1400-byte segments): %.1f MB/s".format(mb / up))
        upDone.countDown()
        assertTrue("upload completes: ${srv.received().size} of $n (sent=$sent, elapsed ${(System.currentTimeMillis() - tStart) / 1000}s, upWindow=${TcpBridge.upWindow()}, readBuffer=${TcpBridge.readBuffer()}); progress (one line per second):\n$prog", srv.received().size >= n); rx.close()
    }

    // ---------------------------------------------------------------- hardening
    /* every wall-clock bound in this file goes through Slow.ms: a loaded machine (YTF_SLOW_FACTOR) must not turn a bounded wait into a red test */
    private fun pollUntil(ms: Long, f: () -> Boolean): Boolean { val e = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(ms); while (System.currentTimeMillis() < e) { if (f()) return true; Thread.sleep(5) }; return f() }
    /* A wait for "this has NOT happened yet" is a lower bound, and it must stay inside the fixed linger the product uses (2 s).
       Slow.ms would stretch it past the linger and turn the claim upside down, so this one deliberately does not scale. */
    private fun pollUntilRaw(ms: Long, f: () -> Boolean): Boolean { val e = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < e) { if (f()) return true; Thread.sleep(5) }; return f() }
    private fun fds() = java.io.File("/proc/self/fd").list()?.size ?: -1

    @Test fun fastClientAgainstSlowOriginIsHeldBackByTheAdvertisedWindow() {
        val total = 8 * 1024 * 1024
        /* A slow origin, throttled by BYTES at ~3 MB/s (5 ms per 16 KB) rather than by read call. Loopback read sizes vary
           with how the bridge forwards (one 1400-byte segment, or 16 KB coalesced), so a fixed sleep per read made the drain
           up to ten times slower than the rate this case documents and left "origin got everything" measuring the read
           granularity under load instead of the backpressure: 8 MB at 1400 bytes per 5 ms needs 30 s on its own. */
        val srv = Srv { c, s ->
            val i = c.getInputStream(); val b = ByteArray(16384); var n = 0L; val t0 = System.nanoTime()
            while (true) {
                val r = i.read(b); if (r < 0) break
                synchronized(s.got) { s.got.write(b, 0, r) }
                n += r
                val ahead = n * 5_000_000L / 16384L - (System.nanoTime() - t0)
                if (ahead > 0) Thread.sleep(ahead / 1_000_000L, (ahead % 1_000_000L).toInt())
            }
            s.eof.countDown()
        }
        val c = C(40010, srv.port); c.syn()!!; val rx = c.autoAck()   /* ackWin is seeded with c.sndNxt by autoAck: seeding the loose lastAck did nothing, the loop reads ackWin */
        val blk = pattern(1400, 4); var sent = 0; val t0 = System.nanoTime()
        val seg = 1400
        /* The verdict is protocol state, not the clock: a round either hands a new byte to the bridge or retransmits from
           snd.una like a real stack, and the case fails when 400 rounds in a row accept no new byte. A slow machine only makes
           the run longer (each round waits for the bridge's ACK, with a guard against a bridge gone silent), never red: a
           window that reopens lets the next round send again, which resets the count. The loop ends only when the whole total
           is handed over AND the bridge has acknowledged all of it: stopping at "handed over" leaves a dropped tail segment
           unretransmitted, so the origin stays one window short for ever and the case reads as a bridge stall that never
           happened. */
        val staleLimit = 400
        var stale = 0; var rounds = 0; var reopened = false
        while (stale <= staleLimit) {
            /* the ack and the window must come from the SAME packet: two volatile reads tear under load (a fresh ack with a
               stale-high window inflates the room by whatever the bridge queued in between, and the client then overruns) */
            val aw = rx.ackWin.get(); val lastAck = aw ushr 16; val lastWin = (aw and 0xFFFFL).toInt()
            val inflight = (c.sndNxt - lastAck) and M
            if (sent >= total && inflight == 0L) break
            val room = lastWin - inflight
            rounds++
            val sentBefore = sent
            if (room >= 1 && sent < total) {
                val k = minOf(seg, total - sent, room.toInt()); c.data(blk.copyOf(k)); sent += k
            } else {
                /* A real stack does not sit on a shut window with bytes unacknowledged: after its retransmission timeout it
                   repeats from snd.una (and later probes the window). The bridge may drop a segment that overran the window it
                   had advertised, and those bytes are never acknowledged, so a client that sends each byte once waits for
                   ever. The pattern repeats every segment, so repeating blk at snd.una is the same byte stream. */
                val beforeAck = lastAck; val beforeWin = lastWin
                if (inflight > 0) {
                    /* retransmit from snd.una: these are the bytes the bridge dropped when they overran its window */
                    c.data(blk.copyOf(minOf(seg.toLong(), inflight).toInt()), seq = lastAck, advance = false)
                } else {
                    /* nothing in flight: a zero-window probe carries ONE new byte, so snd.nxt moves with it (a probe at
                       snd.una with an empty flight made the bridge ack one byte past sndNxt and wrapped in-flight to 2^32-1) */
                    c.data(blk.copyOf(1)); sent += 1
                }
                rx.awaitProgress(beforeAck, beforeWin)
                if ((rx.ackWin.get() and 0xFFFFL) >= 2 * seg) reopened = true
            }
            if (sent == sentBefore) stale++ else stale = 0
        }
        val sendS = (System.nanoTime() - t0) / 1e9
        assertTrue("client sent everything: $staleLimit rounds in a row accepted no new byte ($rounds rounds total): sent=$sent of $total, lastWin=${rx.lastWin}, acks=${rx.acks}, rst=${rx.rstSeen}, peakQueued=${bridge.peakQueued.get()}, flows=${bridge.activeFlows}",
            sent >= total)
        assertTrue("a shut window must reopen: the client was never told ${2 * seg} bytes of room again after the first shut (lastWin=${rx.lastWin})", reopened)
        assertTrue("origin got everything: origin received ${srv.received().size} of $total (peakQueued=${bridge.peakQueued.get()}, flows=${bridge.activeFlows})", pollUntil(30_000) { srv.received().size >= total })
        println("backpressure: peak bytes queued for a slow origin = ${bridge.peakQueued.get()} (8 MB upload, origin ~3 MB/s), client needed %.1f s".format(sendS))
        assertTrue("queue must stay near one window, was ${bridge.peakQueued.get()}", bridge.peakQueued.get() <= 128 * 1024)
        assertArrayEquals(blk, srv.received().copyOf(1400)); rx.close()
    }
    @Test fun dataAfterOurFinGetsAnRstNotAnAck() {
        val srv = Srv { c, s -> s.drain(c); Thread.sleep(1000) }
        val c = C(40011, srv.port); c.syn()!!
        c.data("one".toByteArray()); c.fin()
        assertTrue(srv.eof.await(3, TimeUnit.SECONDS))
        while (wire.q.poll() != null) {}
        c.data("late".toByteArray())
        val r = wire.next { it.dPort == 40011 }!!
        assertTrue("a segment after the peer's FIN is a protocol violation: RST (got flags ${r.flags})", r.rst)
        assertTrue("flow is gone", pollUntil(2000) { bridge.activeFlows == 0 })
    }
    @Test fun orderlyCloseDoesNotLingerTwoSeconds() {
        val srv = Srv { c, _ -> c.getOutputStream().write("bye".toByteArray()); c.getOutputStream().flush(); c.close() }
        val c = C(40012, srv.port); c.syn()!!; c.data("hi".toByteArray())
        val d = wire.next { it.dPort == 40012 && it.data.isNotEmpty() }!!
        c.rcvNxt = (d.seq + d.data.size) and M
        val f = wire.next { it.dPort == 40012 && it.fin }!!
        c.rcvNxt = (f.seq + 1) and M
        c.send(c.pkt(0x11, c.sndNxt, c.rcvNxt)); c.sndNxt = (c.sndNxt + 1) and M          // ACK our FIN + send ours
        val t0 = System.currentTimeMillis()
        val gone = pollUntil(1500) { bridge.activeFlows == 0 }
        println("orderly close: flow removed after ${System.currentTimeMillis() - t0} ms")
        assertTrue("both sides closed and acked: the flow must go at once, not after a 2 s sleep", gone && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(1400))
    }
    @Test fun originResetMidStreamResetsTheClientAndFreesTheFlow() {
        val srv = Srv { c, _ -> c.getOutputStream().write(pattern(5000)); c.getOutputStream().flush(); Thread.sleep(200); c.setSoLinger(true, 0); c.close() }
        val c = C(40013, srv.port); c.syn()!!; val rx = c.autoAck(); c.data("go".toByteArray())
        assertTrue("client is reset", pollUntil(5000) { rx.rstSeen }); assertTrue("some data made it first: ${rx.total.get()}", rx.total.get() > 0)
        assertTrue("flow freed", pollUntil(3000) { bridge.activeFlows == 0 }); rx.close()
    }
    @Test fun originClosesWhileClientKeepsSendingEndsCleanly() {
        val th0 = com.ytfocus.app.StableBaseline.threads()
        val srv = Srv { c, _ -> Thread.sleep(100); c.close() }
        val c = C(40014, srv.port); c.syn()!!; val rx = c.autoAck(); c.data("start".toByteArray())
        val blk = pattern(1400, 6)
        for (i in 0 until 300) { c.data(blk); Thread.sleep(2) }                  // 420 KB into a closed origin
        assertTrue("client sees our FIN or RST", pollUntil(3000) { rx.fin || rx.rstSeen })
        assertTrue("flow freed", pollUntil(5000) { bridge.activeFlows == 0 })
        assertTrue("threads back: ${Thread.activeCount()} vs $th0", pollUntil(5000) { Thread.activeCount() <= th0 + 3 }); rx.close()
    }
    @Test fun maxFlowsConnectedFlowsOpenedAndResetTenTimesLeakNothing() {
        val cap = TcpBridge.MAX_FLOWS; val closed = java.util.concurrent.atomic.AtomicInteger()
        val srv = Srv { c, s -> val i = c.getInputStream(); val b = ByteArray(1024); while (true) { if (i.read(b) < 0) break }; closed.incrementAndGet(); c.close() }
        Thread.sleep(com.ytfocus.app.Slow.ms(200)); val th0 = com.ytfocus.app.StableBaseline.threads(); val fd0 = fds()
        for (round in 1..10) {
            val cs = (0 until cap).map { C(30000 + it, srv.port) }
            /* A real stack retransmits a SYN it got no answer to, and the bridge may answer one with a RST while its worker
               pool is full: 256 idle workers are held for 10 s after a flow ends, so a round that follows a full one can be
               refused for a while (docs/KNOWN_LIMITS.md, tier 3). The handshake is retried inside the same poll window; the
               round still has to reach exactly `cap` upstream connections, and nothing is relaxed about the leak. */
            val open = java.util.Collections.synchronizedSet(HashSet<Int>())
            val deadline = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(15_000)
            while (open.size < cap && System.currentTimeMillis() < deadline) {
                for (i in 0 until cap) if (!open.contains(i)) cs[i].send(cs[i].pkt(0x02, cs[i].isn, 0, mss = 1460))
                var seen = 0
                while (seen < cap * 2) {
                    val p = wire.q.poll() ?: break
                    seen++
                    val i = p.dPort - 30000
                    if (i !in 0 until cap || !p.syn || !p.hasAck || open.contains(i)) continue
                    val c = cs[i]
                    c.serverIsn = p.seq; c.rcvNxt = (p.seq + 1) and M; c.sndNxt = (c.isn + 1) and M
                    c.send(c.pkt(0x10, c.sndNxt, c.rcvNxt))
                    open.add(i)
                }
                if (open.size < cap) Thread.sleep(100)
            }
            assertEquals("round $round: all $cap connected upstream (${srv.conns.get()}, handshakes ${open.size})", cap, open.size)
            cs.forEach { it.data("x".toByteArray()) }
            assertTrue("round $round: all $cap connected upstream (${srv.conns.get()})", pollUntil(15_000) { srv.conns.get() >= round * cap })
            cs.forEach { it.send(it.pkt(0x04, it.sndNxt, 0)) }
            assertTrue("round $round: flows freed (${bridge.activeFlows})", pollUntil(10_000) { bridge.activeFlows == 0 })
            assertTrue("round $round: upstream sockets closed by the bridge (${closed.get()} of ${round * cap})", pollUntil(10_000) { closed.get() >= round * cap })
            while (wire.q.poll() != null) {}
        }
        assertTrue("worker threads released: busy=${bridge.busyWorkers}", pollUntil(10_000) { bridge.busyWorkers == 0 })
        /* a pump thread sits in toUp.poll(500 ms) and exits on its next wake-up after kill: bounded wait, not an instant check */
        assertTrue("no pump threads left (${Thread.getAllStackTraces().keys.count { it.name == "ytf-tcp-up" && it.isAlive }})", pollUntil(5_000) { Thread.getAllStackTraces().keys.count { it.name == "ytf-tcp-up" && it.isAlive } == 0 })
        println("churn 10x$cap: threads $th0 -> ${Thread.activeCount()}, fds $fd0 -> ${fds()}")
        assertTrue("fd leak $fd0 -> ${fds()}", pollUntil(10_000) { fds() <= fd0 + 6 })
    }

    private fun status(k: String) = java.io.File("/proc/self/status").readLines().first { it.startsWith("$k:") }.substringAfter(':').trim().substringBefore(' ').toLong()
    private fun idleWorkers() = Thread.getAllStackTraces().keys.count { it.name == "ytf-tcp" && it.isAlive }

    @Test fun idleWorkerThreadsAreReleasedWithin15SecondsOfTheLastFlow() {
        val srv = Srv { c, _ -> val i = c.getInputStream(); val b = ByteArray(1024); while (true) { if (i.read(b) < 0) break }; c.close() }
        Thread.sleep(com.ytfocus.app.Slow.ms(200)); val rss0 = status("VmRSS"); val th0 = status("Threads")
        val cs = (0 until TcpBridge.MAX_FLOWS).map { C(30000 + it, srv.port) }
        cs.forEach { it.syn() }; cs.forEach { it.data("x".toByteArray()) }
        assertTrue(pollUntil(15_000) { srv.conns.get() >= TcpBridge.MAX_FLOWS })
        val rssPeak = status("VmRSS"); val thPeak = status("Threads")
        cs.forEach { it.send(it.pkt(0x04, it.sndNxt, 0)) }
        assertTrue(pollUntil(10_000) { bridge.activeFlows == 0 && bridge.busyWorkers == 0 })
        val t0 = System.currentTimeMillis()
        val freed = pollUntil(15_000) { idleWorkers() <= 8 }
        val rss1 = status("VmRSS"); val th1 = status("Threads")
        println("worker pool: threads $th0 -> $thPeak (${TcpBridge.MAX_FLOWS} flows) -> $th1 after ${System.currentTimeMillis() - t0} ms idle; VmRSS KB $rss0 -> $rssPeak -> $rss1")
        assertTrue("${TcpBridge.MAX_FLOWS} idle ytf-tcp threads must not linger for the default 60 s: ${idleWorkers()} left after 15 s", freed)
    }

    /* The client stops reading (paused video, backgrounded tab) and its window stays shut. The old code
       marked the flow dead and sent nothing, leaving a half-open connection. It must be reset. */
    @Test fun aStalledClientGetsAnRstNotSilence() {
        bridge.zeroWindowKillMs = 600
        val srv = Srv { c, _ -> c.getInputStream().read(); c.getOutputStream().write(ByteArray(300_000) { 0x41 }); c.getOutputStream().flush(); Thread.sleep(6000) }
        val c = C(40090, srv.port); c.syn()!!
        c.data("go\n".toByteArray())
        val rst = wire.next(8000) { it.dPort == 40090 && it.rst }
        assertNotNull("flow stalled on a shut window must end with an RST", rst)
    }

    // ------------------------------------------------ fault paths: the proxy behind the bridge dies

    private fun hello(sni: String): ByteArray {
        val n = sni.toByteArray(Charsets.US_ASCII)
        val list = byteArrayOf(0x00, (n.size shr 8).toByte(), n.size.toByte()) + n
        val body = byteArrayOf((list.size shr 8).toByte(), list.size.toByte()) + list
        val e = byteArrayOf(0x00, 0x00, (body.size shr 8).toByte(), body.size.toByte()) + body
        val c = byteArrayOf(0x03, 0x03) + ByteArray(32) + byteArrayOf(0) + byteArrayOf(0x00, 0x02, 0x13, 0x01) + byteArrayOf(0x01, 0x00) +
            byteArrayOf((e.size shr 8).toByte(), e.size.toByte()) + e
        val hs = byteArrayOf(0x01, 0, (c.size shr 8).toByte(), c.size.toByte()) + c
        return byteArrayOf(0x16, 0x03, 0x01, (hs.size shr 8).toByte(), hs.size.toByte()) + hs
    }
    private fun rebuildBridge(proxyPort: Int) { bridge.shutdown(); bridge = TcpBridge({ }, wire, proxyPort); bridge.testLog = { blog.add(it) } }
    private fun endsFlow(cPort: Int, ms: Long = 12_000) = wire.next(ms) { it.dPort == cPort && (it.rst || it.fin) }

    /* Proxy crashed: nothing listens on its port. The browser must hear about it (RST), not hang. */
    @Test fun proxyDownResetsTheClientFlow() {
        val dead = ServerSocket(0).also { val p = it.localPort; it.close(); rebuildBridge(p) }
        val c = C(40101, 443); c.syn()!!
        c.data(hello("www.youtube.com"))
        assertNotNull("client must get RST or FIN when the proxy is down", endsFlow(40101))
    }

    /* Proxy dies right after accepting: the 200 never comes. */
    @Test fun proxyThatClosesWithoutAnswerResetsTheClientFlow() {
        val ps = ServerSocket(0).also { servers.add(it) }
        thread(isDaemon = true) { try { while (true) ps.accept().close() } catch (_: Exception) {} }
        rebuildBridge(ps.localPort)
        val c = C(40102, 443); c.syn()!!
        c.data(hello("www.youtube.com"))
        assertNotNull(endsFlow(40102))
    }

    /* Proxy answers with an error status (for example 502 when its upstream is gone). */
    @Test fun proxyErrorStatusResetsTheClientFlow() {
        val ps = ServerSocket(0).also { servers.add(it) }
        thread(isDaemon = true) { try { while (true) { val s = ps.accept(); s.getInputStream().read(ByteArray(512)); s.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n".toByteArray()); s.close() } } catch (_: Exception) {} }
        rebuildBridge(ps.localPort)
        val c = C(40103, 443); c.syn()!!
        c.data(hello("www.youtube.com"))
        assertNotNull(endsFlow(40103))
    }

    /* Proxy dies in the middle of a transfer after a good CONNECT. */
    @Test fun proxyDyingMidTransferEndsTheClientFlow() {
        val ps = ServerSocket(0).also { servers.add(it) }
        thread(isDaemon = true) { try { while (true) { val s = ps.accept(); s.getInputStream().read(ByteArray(512)); s.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray()); s.getOutputStream().write(ByteArray(3000) { 0x42 }); s.getOutputStream().flush(); Thread.sleep(300); s.setSoLinger(true, 0); s.close() } } catch (_: Exception) {} }
        rebuildBridge(ps.localPort)
        val c = C(40104, 443); c.syn()!!
        c.data(hello("www.youtube.com"))
        assertNotNull("flow must end when the proxy connection dies", endsFlow(40104))
    }

    /* Blind flows used to go through ProxyServer.tunnel, which cut a tunnel silent in both directions for 5 min.
       Now the bridge connects to the origin itself, so it must do the same or a dead Wi-Fi link leaks flows until the flow cap. */
    @Test fun aFlowSilentInBothDirectionsIsEndedByTheBridge() {
        bridge.idleKillMs = 800; bridge.idleKillOtherMs = 800   /* no SNI here, so the "other" limit applies */
        val srv = Srv { c, _ -> c.getInputStream().read(); Thread.sleep(15_000) }
        val c = C(40111, srv.port); c.syn()!!
        c.data("hi\n".toByteArray())
        assertNotNull("silent flow must be ended with RST or FIN", wire.next(8000) { it.dPort == 40111 && (it.rst || it.fin) })
    }

    @Test fun aSlowButActiveDownloadIsNotCutByTheIdleRule() {
        bridge.idleKillMs = 800
        val srv = Srv { c, _ -> c.getInputStream().read(); repeat(6) { c.getOutputStream().write(ByteArray(100) { 0x41 }); c.getOutputStream().flush(); Thread.sleep(400) }; c.close() }
        val c = C(40112, srv.port); c.syn()!!
        val r = c.autoAck()
        c.data("go\n".toByteArray())
        assertTrue("all 600 bytes arrive", r.waitFor(600, 8000))
        r.close()
    }

    /* A websocket or long poll without ping is silent for minutes and still alive. Only YouTube names keep the short limit. */
    @Test fun aNonYouTubeFlowSilentPastTheShortLimitIsKept() {
        bridge.idleKillMs = 500; bridge.idleKillOtherMs = 60_000
        val srv = Srv { c, _ -> c.getInputStream().read(); Thread.sleep(15_000) }
        val c = C(40113, srv.port); c.syn()!!
        c.data("hi\n".toByteArray())
        assertNull("a silent non-YouTube flow must not be reset after the short limit", wire.next(2500) { it.dPort == 40113 && (it.rst || it.fin) })
    }

    /** network switch: a flow to a silent origin (old network, half-open) must be reset now, not after the 5 to 30 minute idle limit */
    @Test fun resetFlowsResetsClientsAndFreesAllFlows() {
        val srv = Srv { c, s -> s.drain(c) }
        /* no Receiver here: each Receiver takes every packet off the shared wire and drops the ones for other ports, so the first one ate the second client's SYN-ACK (b.syn() was null) */
        val a = C(40101, srv.port); a.syn()!!; a.data("one".toByteArray())
        val b = C(40102, srv.port); b.syn()!!; b.data("two".toByteArray())
        assertTrue(pollUntil(3000) { bridge.activeFlows == 2 })
        bridge.resetFlows()
        val seen = HashSet<Int>(); val end = System.currentTimeMillis() + 5000
        while (seen.size < 2 && System.currentTimeMillis() < end) { val pk = wire.q.poll(200, TimeUnit.MILLISECONDS) ?: continue; if (pk.rst && (pk.dPort == 40101 || pk.dPort == 40102)) seen.add(pk.dPort) }
        assertEquals("both clients reset", setOf(40101, 40102), seen)
        assertTrue("flows freed", pollUntil(3000) { bridge.activeFlows == 0 })
    }

    // ---------------------------------------------------------------- lane/proxy-tcp

    @Test fun clientMssBelow1400LimitsEverySegmentWeSend() {
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); c.getOutputStream().write(pattern(30_000, 5)); c.getOutputStream().flush(); Thread.sleep(2000) }
        val c = C(40101, srv.port); c.syn(mss = 1200)!!; val rx = c.autoAck()
        c.data(pattern(100, 1)); assertTrue(rx.waitFor(30_000, 10_000)); rx.close()
        println("client mss 1200: max payload ${wire.maxPayload}")
        assertTrue("a client that said MSS 1200 must never get more (got ${wire.maxPayload})", wire.maxPayload in 1..1200)
    }
    @Test fun clientWithoutMssOptionGets536AtMost() {
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); c.getOutputStream().write(pattern(20_000, 6)); c.getOutputStream().flush(); Thread.sleep(2000) }
        val c = C(40102, srv.port); c.syn(mss = 0)!!; val rx = c.autoAck()
        c.data(pattern(100, 1)); assertTrue(rx.waitFor(20_000, 10_000)); rx.close()
        assertTrue("RFC 9293: no MSS option means 536 (got ${wire.maxPayload})", wire.maxPayload in 1..536)
    }
    @Test fun aNewSynWithAnotherSequenceNumberOnTheSamePortsStartsANewConnection() {
        val srv = Srv { c, s -> s.drain(c) }
        val a = C(40103, srv.port, isn = 1000L); a.syn()!!
        val b = C(40103, srv.port, isn = 777_000L)
        b.send(b.pkt(0x02, 777_000L, 0, mss = 1460))
        val sa = wire.next { it.dPort == 40103 && it.syn && it.hasAck }
        assertNotNull("answered", sa); assertEquals("the SYN-ACK acknowledges the NEW connection's SYN, not the old one", 777_001L, sa!!.ack)
    }
    @Test fun aRetransmittedSynIsAnsweredAgainWithoutASecondUpstreamConnection() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40104, srv.port, isn = 5000L); c.send(c.pkt(0x02, 5000L, 0, mss = 1460))
        val first = wire.next { it.dPort == 40104 && it.syn }!!; c.send(c.pkt(0x02, 5000L, 0, mss = 1460)); val again = wire.next { it.dPort == 40104 && it.syn }
        assertNotNull(again); assertEquals(first.seq, again!!.seq); assertEquals(5001L, again.ack)
        c.send(c.pkt(0x10, 5001L, first.seq + 1)); c.sndNxt = 5001L; c.rcvNxt = (first.seq + 1) and M; c.data("x".toByteArray()); Thread.sleep(com.ytfocus.app.Slow.ms(300)); assertEquals(1, srv.conns.get())
    }
    @Test fun aRetransmittedFinIsAckedAgain() {
        val srv = Srv { c, s -> s.drain(c); Thread.sleep(800) }
        val c = C(40105, srv.port); c.syn()!!; c.data("abc".toByteArray()); c.fin()
        assertNotNull("first FIN acked", wire.next { it.dPort == 40105 && it.hasAck && it.ack == c.sndNxt })
        wire.q.clear()
        c.send(c.pkt(0x11, (c.sndNxt - 1) and M, c.rcvNxt))   /* the same FIN again */
        assertNotNull("the repeat is acked too, or the client keeps retransmitting it", wire.next(1500) { it.dPort == 40105 && it.hasAck && it.ack == c.sndNxt })
    }

    // ---------------------------------------------------------------- lane/proxy-tcp2: odd packets

    private fun flowsGone(ms: Long = 5000): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (bridge.activeFlows == 0) return true; Thread.sleep(20) }; return bridge.activeFlows == 0 }
    private fun waitReceived(srv: Srv, n: Int, ms: Long = 3000): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (srv.received().size >= n) return true; Thread.sleep(10) }; return false }

    @Test fun anAckFromTheFutureDoesNotChangeTheClientWindow() {
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); Thread.sleep(400); c.getOutputStream().write(pattern(20_000, 9)); c.getOutputStream().flush(); Thread.sleep(1500) }
        val c = C(40201, srv.port); c.syn()!!
        val bogus = c.pkt(0x10, c.sndNxt, (c.serverIsn + 1 + 1_000_000L) and M); bogus[34] = 0; bogus[35] = 0   /* acks bytes we never sent and says window 0 */
        c.send(bogus)
        val rx = c.autoAck(); c.data(pattern(10, 1))
        assertTrue("data still flows (the bogus segment must not shut the window)", rx.waitFor(20_000, 4000)); rx.close()
    }
    @Test fun rstOutsideTheWindowDoesNotKillTheFlowButOneInsideDoes() {
        val srv = Srv { c, s -> s.drain(c); Thread.sleep(500) }
        val c = C(40202, srv.port); c.syn()!!
        c.send(c.pkt(0x04, (c.sndNxt + 3_000_000L) and M, 0)); c.send(c.pkt(0x04, (c.sndNxt - 100) and M, 0)); c.send(c.pkt(0x04, (c.sndNxt + 1_000_000L) and M, 0))   /* ISN is 1000: 12345 would be inside the 65535 window */
        c.data("hello".toByteArray())
        assertTrue("a stale or forged RST leaves the flow alone", waitReceived(srv, 5)); assertEquals(1, bridge.activeFlows)
        c.send(c.pkt(0x04, (c.sndNxt + 10) and M, 0))   /* inside the receive window */
        assertTrue("an RST inside the window ends it", flowsGone())
    }
    @Test fun synWithFinIsNotAConnection() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40203, srv.port); c.send(c.pkt(0x03, 1000L, 0, mss = 1460))
        assertNull("no SYN-ACK", wire.next(500) { it.dPort == 40203 && it.syn }); assertEquals(0, bridge.activeFlows); assertEquals(0, srv.conns.get())
    }
    @Test fun dataWithoutTheAckBitIsNotForwarded() {
        val srv = Srv { c, s -> s.drain(c); Thread.sleep(600) }
        val c = C(40204, srv.port); c.syn()!!
        c.send(c.pkt(0x08, c.sndNxt, c.rcvNxt, "evil".toByteArray()))
        c.data("good".toByteArray())
        assertTrue(waitReceived(srv, 4)); assertEquals("good", String(srv.received()))
    }
    @Test fun badDataOffsetsAreDroppedAndTheNextGoodSegmentStillWorks() {
        val srv = Srv { c, s -> s.drain(c); Thread.sleep(600) }
        val c = C(40205, srv.port); c.syn()!!
        for (words in listOf(0, 1, 4, 15)) { val p = c.pkt(0x18, c.sndNxt, c.rcvNxt, "evil".toByteArray()); p[32] = (words shl 4).toByte(); c.send(p) }
        c.data("good".toByteArray())
        assertTrue(waitReceived(srv, 4)); assertEquals("good", String(srv.received()))
    }
    @Test fun truncatedPacketsAtEveryLengthAreIgnored() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40206, srv.port); c.syn()!!
        val p = c.pkt(0x18, c.sndNxt, c.rcvNxt, "abcdef".toByteArray())
        for (n in 0..p.size - 1) bridge.handle(p, n, 20)
        assertEquals("only the whole packet counts", 1, bridge.activeFlows); c.data("x".toByteArray()); assertTrue(waitReceived(srv, 1))
    }
    @Test fun aSynWithAZeroLengthOptionIsStillAnswered() {
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40207, srv.port); val p = c.pkt(0x02, 1000L, 0, mss = 1460); p[40] = 3; p[41] = 0; p[42] = 1; p[43] = 1
        c.send(p)
        assertNotNull("answered, no hang in option parsing", wire.next { it.dPort == 40207 && it.syn && it.hasAck })
    }
    @Test fun mutatedHeadersNeverThrowAndEveryFlowIsEventuallyFreed() {
        bridge.idleKillMs = 1000; bridge.idleKillOtherMs = 1000
        val srv = Srv { c, s -> s.drain(c) }
        val c = C(40208, srv.port); c.syn()!!
        val base = listOf(c.pkt(0x02, 1000L, 0, mss = 1460), c.pkt(0x18, c.sndNxt, c.rcvNxt, "abcdef".toByteArray()), c.pkt(0x10, c.sndNxt, c.rcvNxt), c.pkt(0x11, c.sndNxt, c.rcvNxt), c.pkt(0x04, c.sndNxt, 0))
        val rnd = java.util.Random(7)
        repeat(3000) {
            val p = base[rnd.nextInt(base.size)].copyOf()
            repeat(1 + rnd.nextInt(4)) { p[20 + rnd.nextInt(p.size - 20).coerceAtMost(25)] = rnd.nextInt(256).toByte() }
            val n = if (rnd.nextInt(4) == 0) rnd.nextInt(p.size + 1) else p.size
            bridge.handle(p, n, 20)
        }
        assertTrue("no flow is left behind (${bridge.activeFlows})", flowsGone(30_000))
    }

    // ---------------------------------------------------------------- lane/proxy-tcp3: a long flow

    @Test fun slowThenFast50MbWrapsTheSequenceMidStreamAndTheFlowIsFreedAtTheEnd() {
        val n = 50 * 1024 * 1024; val blk = pattern(65536, 2)
        bridge.isnSource = { (0x1_0000_0000L - 25L * 1024 * 1024) }   /* the server sequence passes 2^32 half way through the download */
        val srv = Srv { c, s ->
            Thread { s.drain(c) }.start()
            val o = c.getOutputStream(); var left = n; var i = 0
            while (left > 0) { val k = minOf(left, blk.size); o.write(blk, 0, k); left -= k; if (i++ < 32) { o.flush(); Thread.sleep(20) } }   /* the first 2 MB slowly, then as fast as it goes */
            o.flush(); Thread.sleep(300); c.close()
        }
        val c = C(40301, srv.port, isn = 0x1_0000_0000L - 1024 * 1024); c.syn()!!
        val rx = c.autoAck(); c.data(blk.copyOf(1400))
        assertTrue("got ${rx.total.get()} of $n, outOfOrder=${rx.outOfOrder}", rx.waitFor(n, 90_000))
        assertTrue("the server sequence wrapped (rcvNxt ${c.rcvNxt})", c.rcvNxt < 40L * 1024 * 1024)
        val got = rx.bytes(); assertEquals(n, got.size); var bad = -1; for (i in got.indices) if (got[i] != blk[i and 0xFFFF]) { bad = i; break }
        assertEquals("every byte in order across the wrap", -1, bad); assertEquals(0, rx.outOfOrder)
        assertTrue("origin closed: the bridge sends its FIN", pollUntil(5000) { rx.fin })
        assertTrue("segments stay within the MSS (${wire.maxPayload}) and packets within the MTU", wire.maxPayload <= 1400 && wire.maxTotal <= 1500)
        assertTrue("queued upstream bytes stay within one window: ${bridge.peakQueued.get()}", bridge.peakQueued.get() <= 65535)
        c.fin(); rx.close()
        assertTrue("the flow is freed at the end (${bridge.activeFlows} left)", flowsGone(6000))
    }
    @Test fun noMoreThanTheAdvertisedWindowIsEverInFlightAndTheDownloadCompletes() {
        val n = 1024 * 1024; val win = 4096
        val srv = Srv { c, s -> Thread { s.drain(c) }.start(); val o = c.getOutputStream(); o.write(pattern(n, 3)); o.flush(); Thread.sleep(2500) }
        val c = C(40303, srv.port); c.syn()!!
        val go = c.pkt(0x18, c.sndNxt, c.rcvNxt, "go".toByteArray()); go[34] = (win shr 8).toByte(); go[35] = win.toByte(); c.send(go); c.sndNxt = (c.sndNxt + 2) and M
        var got = 0L; var maxOut = 0L; val t0 = System.currentTimeMillis()
        while (got < n && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(60_000)) {
            val p = wire.q.poll(200, TimeUnit.MILLISECONDS) ?: continue
            if (p.dPort != 40303 || p.data.isEmpty() || p.seq != c.rcvNxt) continue
            maxOut = maxOf(maxOut, ((p.seq + p.data.size - c.rcvNxt) and M))   /* sent by the bridge and not yet acknowledged by this client, counting this segment */
            got += p.data.size; c.rcvNxt = (c.rcvNxt + p.data.size) and M
            val a = c.pkt(0x10, c.sndNxt, c.rcvNxt); a[34] = (win shr 8).toByte(); a[35] = win.toByte(); c.send(a)
        }
        assertEquals("all of it arrived through a 4 KiB window", n.toLong(), got)
        assertTrue("a segment went past the client's $win B window (max outstanding $maxOut)", maxOut <= win)
    }
    @Test fun zeroWindowKillIsCountedInTimeNotInWakeUps() {
        bridge.zeroWindowKillMs = com.ytfocus.app.Slow.ms(2500).toInt()   /* the loop below runs Slow.ms(2000): limit and wait scale together */
        val srv = Srv { c, _ -> c.getInputStream().read(); c.getOutputStream().write(ByteArray(300_000) { 0x41 }); c.getOutputStream().flush(); Thread.sleep(8000) }
        val c = C(40304, srv.port); c.syn()!!; c.data("go\n".toByteArray())
        val t0 = System.currentTimeMillis()
        /* a client in zero-window answers every probe or segment with a zero-window ACK that acknowledges nothing new */
        while (System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(2000)) { val a = c.pkt(0x10, c.sndNxt, c.serverIsn + 1 and M); a[34] = 0; a[35] = 0; c.send(a); Thread.sleep(20) }
        var early: P? = null; while (true) { val p = wire.q.poll() ?: break; if (p.dPort == 40304 && p.rst) early = p }
        assertNull("no RST before 2500 ms of stall, however many ACKs arrive (each ACK used to count as 200 ms)", early)
        assertNotNull("and then the RST comes", wire.next(3000) { it.dPort == 40304 && it.rst })
    }
    @Test fun aSilentStalledClientIsResetAfterTheConfiguredTimeNotBefore() {
        bridge.zeroWindowKillMs = 1500
        val srv = Srv { c, _ -> c.getInputStream().read(); c.getOutputStream().write(ByteArray(300_000) { 0x41 }); c.getOutputStream().flush(); Thread.sleep(6000) }
        val c = C(40305, srv.port); c.syn()!!; val t0 = System.currentTimeMillis(); c.data("go\n".toByteArray())
        val rst = wire.next(6000) { it.dPort == 40305 && it.rst }; val dt = System.currentTimeMillis() - t0
        assertNotNull(rst); assertTrue("reset after ${dt} ms, expected about 1500 to 2500", dt in 1400..3000)
    }
    @Test fun theZeroWindowLimitIsFiveMinutesByDefault() { assertEquals(300_000, bridge.zeroWindowKillMs); assertTrue("a 45 s pause must not reset a flow", bridge.zeroWindowKillMs > 45_000) }

    // ---------------------------------------------------------------- lane/proxy-tcp4: lingering and leaks

    @Test fun clientClosesFirstThenTheOriginAnswersAndClosesAndTheFlowGoesAtOnce() {
        val srv = Srv { c, s -> s.drain(c); c.getOutputStream().write("tail".toByteArray()); c.getOutputStream().flush(); c.close() }
        val c = C(40401, srv.port); c.syn()!!; c.data("hi".toByteArray()); c.fin()
        val d = wire.next { it.dPort == 40401 && it.data.isNotEmpty() }!!; c.rcvNxt = (d.seq + d.data.size) and M
        val f = wire.next { it.dPort == 40401 && it.fin }!!; c.rcvNxt = (f.seq + 1) and M
        c.send(c.pkt(0x10, c.sndNxt, c.rcvNxt))   /* acks the origin's FIN; our FIN went out before */
        val t0 = System.currentTimeMillis()
        assertTrue("closed by both sides and acked: freed in ${System.currentTimeMillis() - t0} ms", pollUntil(1000) { bridge.activeFlows == 0 })
    }
    @Test fun aClientThatNeverAnswersTheOriginsFinHoldsTheFlowAboutTwoSecondsNotLonger() {
        val srv = Srv { c, _ -> c.getOutputStream().write("bye".toByteArray()); c.getOutputStream().flush(); c.close() }
        val c = C(40402, srv.port); c.syn()!!; c.data("hi".toByteArray())
        val f = wire.next { it.dPort == 40402 && it.fin }!!; val t0 = System.currentTimeMillis()
        assertTrue("still there after 1.2 s (the linger is 2 s)", !pollUntilRaw(1200) { bridge.activeFlows == 0 })
        val gone = pollUntil(3500 - 1200) { bridge.activeFlows == 0 }
        println("client never answers the origin's FIN: flow released ${System.currentTimeMillis() - t0} ms after the FIN (linger 2 s, budget 3.5 s x ${com.ytfocus.app.Slow.factor})")
        assertTrue("gone within 3.5 s of the FIN (took ${System.currentTimeMillis() - t0} ms)", gone)
    }
    @Test fun fiveThousandRandomShortLivesLeakNothing() {
        bridge.idleKillMs = 500; bridge.idleKillOtherMs = 500
        val closed = java.util.concurrent.atomic.AtomicInteger()
        val srv = Srv { c, _ -> val i = c.getInputStream(); val b = ByteArray(1024); while (true) { if (i.read(b) < 0) break }; closed.incrementAndGet(); c.close() }
        Thread.sleep(com.ytfocus.app.Slow.ms(200)); val th0 = com.ytfocus.app.StableBaseline.threads(); val fd0 = fds(); val rnd = java.util.Random(11); var made = 0
        for (batch in 0 until 20) {
            val cs = (0 until 250).map { C(10000 + batch * 250 + it, srv.port) }
            cs.forEach { it.syn() }
            for (c in cs) when (rnd.nextInt(7)) {
                0 -> { c.data("x".toByteArray()); c.send(c.pkt(0x04, c.sndNxt, 0)) }                                   /* data, then an in-window RST */
                1 -> c.send(c.pkt(0x04, c.sndNxt, 0))                                                                   /* RST before any data */
                2 -> { c.data("x".toByteArray()); c.fin(); c.send(c.pkt(0x04, c.sndNxt, 0)) }                           /* FIN, never acked, then RST */
                3 -> { c.data("x".toByteArray()); c.send(c.pkt(0x11, (c.sndNxt + 7) and M, c.rcvNxt)); c.send(c.pkt(0x04, (c.sndNxt + 5) and M, 0)) }   /* a FIN with a wrong sequence, then a later in-window RST */
                4 -> { c.data("x".toByteArray()); c.fin(); c.send(c.pkt(0x18, c.sndNxt, c.rcvNxt, "late".toByteArray())) }                /* data after FIN: the bridge resets it */
                5 -> c.data("x".toByteArray())                                                                          /* abandoned: the idle rule frees it */
                else -> { c.data("x".toByteArray()); c.fin(); c.fin() }                                                 /* FIN twice */
            }
            made += cs.size
            assertTrue("batch $batch: flows freed (${bridge.activeFlows})", flowsGone(20_000)); while (wire.q.poll() != null) {}
        }
        assertEquals(5000, made)
        assertTrue("every upstream socket was closed by the bridge (${closed.get()} of ${srv.conns.get()})", pollUntil(15_000) { closed.get() >= srv.conns.get() })
        assertTrue("worker threads released: busy=${bridge.busyWorkers}", pollUntil(15_000) { bridge.busyWorkers == 0 })
        assertTrue("fds ${fd0} -> ${fds()}", pollUntil(10_000) { fds() <= fd0 + 40 }); assertTrue("threads $th0 -> ${Thread.activeCount()}", pollUntil(20_000) { Thread.activeCount() <= th0 + 40 })
    }
}
