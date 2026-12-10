package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket

/**
 * Idle-socket bookkeeping of OriginPool with a scripted fake SSLSocket (no network). The pool kept at most 8 idle sockets PER HOST,
 * checked the TTL only when that same host was borrowed again, and had no total cap.
 */
class OriginPoolIdleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /** A pooled origin socket: [pending] unread bytes, a read that times out (healthy) or returns EOF ([eof]: the origin closed). */
    private class FakeSsl(var pending: Int = 0, val eof: Boolean = false) : SSLSocket() {
        @Volatile var closed = false
        private val inp = object : InputStream() {
            override fun read(): Int { if (eof) return -1; if (pending > 0) { pending--; return 1 }; throw SocketTimeoutException("scripted") }
            override fun available(): Int = pending
        }
        override fun isClosed() = closed
        override fun close() { closed = true }
        override fun isInputShutdown() = false
        override fun isOutputShutdown() = false
        override fun getInputStream(): InputStream = inp
        override fun getOutputStream(): OutputStream = java.io.ByteArrayOutputStream()
        private var to = 0
        override fun getSoTimeout() = to
        override fun setSoTimeout(t: Int) { to = t }
        override fun getSupportedCipherSuites() = emptyArray<String>()
        override fun getEnabledCipherSuites() = emptyArray<String>()
        override fun setEnabledCipherSuites(s: Array<String>?) {}
        override fun getSupportedProtocols() = emptyArray<String>()
        override fun getEnabledProtocols() = emptyArray<String>()
        override fun setEnabledProtocols(p: Array<String>?) {}
        override fun getSession(): SSLSession? = null
        override fun addHandshakeCompletedListener(l: HandshakeCompletedListener?) {}
        override fun removeHandshakeCompletedListener(l: HandshakeCompletedListener?) {}
        override fun startHandshake() {}
        override fun setUseClientMode(m: Boolean) {}
        override fun getUseClientMode() = true
        override fun setNeedClientAuth(n: Boolean) {}
        override fun getNeedClientAuth() = false
        override fun setWantClientAuth(w: Boolean) {}
        override fun getWantClientAuth() = false
        override fun setEnableSessionCreation(f: Boolean) {}
        override fun getEnableSessionCreation() = true
    }

    private val now = AtomicLong(1_000_000)
    private class TestPool(clock: () -> Long) : OriginPool(protect = {}, clock = clock) {
        val connects = java.util.concurrent.atomic.AtomicInteger()
        override fun connect(host: String, port: Int): SSLSocket { connects.incrementAndGet(); return FakeSsl() }
    }
    private fun pool() = TestPool { now.get() }

    /**
     * HOLE 1: no total cap. 10 hosts x 8 idle = 80 open sockets (descriptors) sit in the pool. The total is capped at 32, and the OLDEST idle
     * socket goes first (the ones given back last are the warmest).
     */
    @Test fun totalIdleSocketsAreCappedAtThirtyTwoOldestFirst() {
        val p = pool(); val all = ArrayList<FakeSsl>()
        for (h in 0 until 10) for (k in 0 until 8) { now.addAndGet(10); val f = FakeSsl(); all += f; p.giveBack("h$h", f) }
        assertEquals(32, p.idleCount())
        assertTrue("the 48 oldest are closed", all.take(48).all { it.closed })
        assertTrue("the 32 newest stay open", all.drop(48).none { it.closed })
    }

    /** HOLE 2: a TTL is only checked when the same host is borrowed again; an idle socket of a host nobody asks for again stays open for ever. sweepIdle() closes what is past idleTtlMs (30 s). */
    @Test fun sweepClosesSocketsPastTheTtlAndKeepsYoungOnes() {
        val p = pool(); val old = FakeSsl(); val young = FakeSsl()
        p.giveBack("a", old); now.addAndGet(25_000); p.giveBack("b", young); now.addAndGet(6_000)   /* old: 31 s, young: 6 s */
        assertEquals(2, p.idleCount())
        assertEquals(1, p.sweepIdle())
        assertTrue(old.closed); assertFalse(young.closed); assertEquals(1, p.idleCount())
        assertEquals("a second sweep finds nothing", 0, p.sweepIdle())
    }

    /** HOLE 3: giveBack only looked at isClosed and the shutdown flags. A socket with unread bytes is out of step with the HTTP framing (the next response would start with garbage): it is closed, never pooled. */
    @Test fun aSocketWithUnreadBytesIsClosedNotPooled() {
        val p = pool(); val dirty = FakeSsl(pending = 5)
        p.giveBack("a", dirty)
        assertTrue(dirty.closed); assertEquals(0, p.idleCount())
    }

    /** Guard, expected to pass once sweepIdle exists: sweep and borrow race. A socket handed out by borrow (pooled = true) is never closed by the sweep, and no socket is handed out twice. */
    @Test fun sweepAndBorrowNeverShareASocket() {
        val p = pool(); val stop = AtomicBoolean(); val bad = java.util.Collections.synchronizedList(mutableListOf<String>())
        val seen = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(java.util.IdentityHashMap<SSLSocket, Boolean>()))
        val giver = Thread { var i = 0; while (!stop.get()) { p.giveBack("h", FakeSsl()); if (++i % 3 == 0) now.addAndGet(20_000) } }
        val sweeper = Thread { while (!stop.get()) p.sweepIdle() }
        val borrower = Thread { repeat(3_000) {
            val (s, pooled) = p.borrow("h", 443)
            if (pooled) { if ((s as FakeSsl).closed) bad += "handed out a closed socket"; if (!seen.add(s)) bad += "handed out twice" }
        }; stop.set(true) }
        listOf(giver, sweeper, borrower).forEach { it.isDaemon = true; it.start() }
        borrower.join(25_000); stop.set(true); giver.join(2_000); sweeper.join(2_000)
        assertEquals(emptyList<String>(), bad.toList())
    }
}
