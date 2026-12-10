package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * lane/fuzz-packets-r5. DNS over TCP (port 53) through TcpBridge. SYNTHETIC packets, no network (the resolver is a lambda). Written, NOT yet run.
 * RED: TcpBridge.dnsResolver / dnsTcpIdleMs do not exist yet; before the change a port-53 flow was relayed raw to the destination,
 * so HTTPS/SVCB queries over TCP got real answers (ECH keys) and YouTube addresses were not learned.
 */
class TcpBridgeDnsTcpTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<ByteArray>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) { q.add(b.copyOfRange(off, off + len)) }
    }
    private val M = 0xFFFFFFFFL
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(8, 8, 8, 8)
    @Before fun up() { bridge = TcpBridge({ }, wire, 1) }
    @After fun down() { bridge.shutdown() }
    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()
    private fun pkt(cPort: Int, seq: Long, ack: Long, flags: Int, data: ByteArray = ByteArray(0)): ByteArray {
        val total = 40 + data.size; val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 6
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4)
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = 0; p[23] = 53
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[32] = 0x50; p[33] = flags.toByte(); p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
        System.arraycopy(data, 0, p, 40, data.size); return p
    }
    private fun feed(p: ByteArray) = bridge.handle(p, p.size, 20)
    private fun name(vararg labels: String): ByteArray { var o = ByteArray(0); for (l in labels) o += byteArrayOf(l.length.toByte()) + l.toByteArray(); return o + byteArrayOf(0) }
    private fun q(id: Int, type: Int, vararg labels: String): ByteArray =
        byteArrayOf((id shr 8).toByte(), id.toByte(), 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) + name(*labels) + byteArrayOf((type shr 8).toByte(), type.toByte(), 0, 1)
    private fun fr(m: ByteArray) = byteArrayOf((m.size shr 8).toByte(), m.size.toByte()) + m
    private fun answerA(query: ByteArray): ByteArray { val e = DnsUtil.questionEnd(query); val r = query.copyOf(e) + byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 1, 2, 3, 4); r[2] = 0x81.toByte(); r[3] = 0x80.toByte(); r[7] = 1; return r }

    private class Conn(val t: TcpBridgeDnsTcpTest, val cp: Int, val isn: Long) {
        var snd = 0L; var rcv = 0L
        fun open() { t.feed(t.pkt(cp, isn, 0, 0x02)); val sa = next(3000) { (it[33].toInt() and 0x12) == 0x12 }!!; rcv = (t.u32(sa, 24) + 1) and t.M; snd = isn + 1; t.feed(t.pkt(cp, snd, rcv, 0x10)) }
        fun send(d: ByteArray) { t.feed(t.pkt(cp, snd, rcv, 0x18, d)); snd += d.size }
        fun next(ms: Long, pred: (ByteArray) -> Boolean): ByteArray? { val end = System.currentTimeMillis() + ms
            while (true) { val left = end - System.currentTimeMillis(); if (left <= 0) return null; val p = t.wire.q.poll(left, TimeUnit.MILLISECONDS) ?: return null; if (t.u16(p, 22) == cp && pred(p)) return p } }
        /** payload bytes the bridge sent us, until [n] bytes or the timeout; acks them */
        fun read(n: Int, ms: Long = 3000): ByteArray { val o = java.io.ByteArrayOutputStream(); val end = System.currentTimeMillis() + ms
            while (o.size() < n) { val left = end - System.currentTimeMillis(); if (left <= 0) break; val p = next(left) { true } ?: break
                if ((p[33].toInt() and 4) != 0) break
                val d = p.copyOfRange(40, p.size); if (d.isNotEmpty() && t.u32(p, 24) == rcv) { o.write(d); rcv = (rcv + d.size) and t.M } }
            return o.toByteArray() }
        fun sawRst(ms: Long) = next(ms) { (it[33].toInt() and 4) != 0 } != null
    }

    @Test fun httpsQueryOverTcpIsAnsweredLocallyAndNeverReachesTheResolver() {
        val seen = java.util.concurrent.CopyOnWriteArrayList<Int>()
        bridge.dnsResolver = { m -> seen += DnsUtil.u16(m, 0); answerA(m) }
        val c = Conn(this, 45001, 100); c.open()
        c.send(fr(q(0x1111, 65, "www", "youtube", "com")))
        val got = c.read(2 + 12 + name("www", "youtube", "com").size + 4)
        assertEquals(0x1111, DnsUtil.u16(got, 2)); assertEquals(0x8180, DnsUtil.u16(got, 4)); assertEquals(0, DnsUtil.u16(got, 8))
        assertTrue("resolver untouched", seen.isEmpty())
    }
    @Test fun severalQueriesInOneConnectionAreAnsweredInOrderWithLengthPrefixes() {
        bridge.dnsResolver = { m -> answerA(m) }
        val c = Conn(this, 45002, 200); c.open()
        val a = q(1, 1, "a", "com"); val h = q(2, 65, "b", "com"); val b = q(3, 1, "c", "com")
        c.send(fr(a) + fr(h) + fr(b))
        val want = 2 + answerA(a).size + 2 + (12 + name("b", "com").size + 4) + 2 + answerA(b).size
        val got = c.read(want); assertEquals(want, got.size)
        var p = 0; val ids = ArrayList<Int>(); while (p < got.size) { val n = u16(got, p); ids += u16(got, p + 2); p += 2 + n }
        assertEquals(listOf(1, 2, 3), ids)
    }
    @Test fun aQuerySplitAcrossSegmentsIsAssembled() {
        bridge.dnsResolver = { m -> answerA(m) }
        val c = Conn(this, 45003, 300); c.open()
        val f = fr(q(7, 1, "split", "com"))
        c.send(f.copyOf(1)); c.send(f.copyOfRange(1, 9)); c.send(f.copyOfRange(9, f.size))
        val got = c.read(2 + answerA(q(7, 1, "split", "com")).size); assertEquals(7, u16(got, 2))
    }
    @Test fun aResolverThatFailsGivesServfailNotSilence() {
        bridge.dnsResolver = { null }
        val c = Conn(this, 45004, 400); c.open()
        c.send(fr(q(9, 1, "down", "com")))
        val got = c.read(2 + 12 + name("down", "com").size + 4); assertEquals(0x8182, u16(got, 4))
    }
    @Test fun aResolverThatThrowsGivesServfail() {
        bridge.dnsResolver = { throw IllegalStateException("boom") }
        val c = Conn(this, 45005, 500); c.open()
        c.send(fr(q(9, 1, "x", "com"))); assertEquals(0x8182, u16(c.read(20), 4))
    }
    @Test fun lengthZeroFrameResetsTheFlow() {
        bridge.dnsResolver = { m -> answerA(m) }
        val c = Conn(this, 45006, 600); c.open(); c.send(byteArrayOf(0, 0, 1, 2, 3))
        assertTrue(c.sawRst(2000)); val t0 = System.currentTimeMillis(); while (bridge.activeFlows > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(2000)) Thread.sleep(10); assertEquals(0, bridge.activeFlows)
    }
    @Test fun aSilentConnectionIsResetAfterTheIdleLimit() {
        bridge.dnsTcpIdleMs = 400; bridge.dnsResolver = { m -> answerA(m) }
        val c = Conn(this, 45007, 700); c.open()
        assertTrue(c.sawRst(3000))
    }
    @Test fun clientCloseEndsTheFlowWithAFin() {
        bridge.dnsResolver = { m -> answerA(m) }
        val c = Conn(this, 45008, 800); c.open(); c.send(fr(q(1, 1, "a", "com"))); c.read(10)
        bridge.handle(pkt(45008, c.snd, c.rcv, 0x11), 40, 20)
        assertNotNull(c.next(3000) { (it[33].toInt() and 1) != 0 })
    }
    @Test fun moreThanMaxDnsFlowsAreRefusedWithRstAndASlotFreesWhenOneEnds() {
        bridge.dnsResolver = { m -> answerA(m) }
        for (i in 0 until 64) feed(pkt(46000 + i, 10, 0, 0x02))
        assertEquals(64, bridge.activeFlows)
        wire.q.clear()
        feed(pkt(46100, 10, 0, 0x02))
        val r = Conn(this, 46100, 10).next(2000) { (it[33].toInt() and 4) != 0 }
        assertNotNull("the 65th TCP/53 flow gets RST", r); assertEquals(64, bridge.activeFlows)
        feed(pkt(46000, 11, 0, 0x04))                                         // one client resets
        val t0 = System.currentTimeMillis(); while (bridge.activeFlows > 63 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(2000)) Thread.sleep(10)
        wire.q.clear(); feed(pkt(46101, 10, 0, 0x02))
        assertNotNull("a slot is free again", Conn(this, 46101, 10).next(2000) { (it[33].toInt() and 0x12) == 0x12 })
    }
    @Test fun aRetransmittedSynOfAnExistingDnsFlowIsNotCountedAgainstTheCap() {
        bridge.dnsResolver = { m -> answerA(m) }; bridge.maxDnsFlows = 1
        feed(pkt(46200, 10, 0, 0x02)); wire.q.clear(); feed(pkt(46200, 10, 0, 0x02))
        assertNotNull(Conn(this, 46200, 10).next(2000) { (it[33].toInt() and 0x12) == 0x12 })
    }
    @Test fun aClientThatResetsWhileTheResolverIsStillWorkingFreesTheFlow() {
        val gate = java.util.concurrent.CountDownLatch(1)
        bridge.dnsResolver = { m -> gate.await(3, TimeUnit.SECONDS); answerA(m) }
        val c = Conn(this, 46300, 300); c.open(); c.send(fr(q(1, 1, "slow", "com")))
        Thread.sleep(200)
        bridge.handle(pkt(46300, c.snd, c.rcv, 0x04), 40, 20)
        assertEquals("RST removes the flow at once", 0, bridge.activeFlows)
        gate.countDown(); Thread.sleep(300)
        bridge.shutdown()
        val t0 = System.currentTimeMillis(); while (bridge.busyWorkers > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(3000)) Thread.sleep(20)
        assertEquals("no worker left behind", 0, bridge.busyWorkers)
    }
    @Test fun withoutAResolverThePortIsHandledAsBefore() {
        // no dnsResolver: the old generic path (not exercised further here): the SYN is still answered
        val c = Conn(this, 45009, 900); c.open(); assertEquals(1, bridge.activeFlows)
    }
}
