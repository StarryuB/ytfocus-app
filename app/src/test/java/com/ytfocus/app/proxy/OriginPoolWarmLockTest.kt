package com.ytfocus.app.proxy

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import org.junit.Assert.*
import org.junit.Test

/**
 * warm() handed its finished connection to the pool while still holding the pool lock: when that giveBack drops the
 * socket (the host's idle deque is full) the close - a TLS alert write that can stall on a dead origin - ran under the
 * lock and froze every other host's borrow/giveBack, breaking the rule clear() and sweepIdle() already follow
 * (close outside the lock). Latch-sequenced, no sleeps in the critical order.
 * NOT COMPILED, NOT RUN by the author; on the old code the borrow in the last assertTrue never returns.
 */
class OriginPoolWarmLockTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /** A pooled origin socket: no unread bytes; close() blocks on [closeGate] so a stalled TLS close can be held open. */
    private class FakeSsl(private val closeGate: CountDownLatch? = null) : SSLSocket() {
        @Volatile var closed = false
        private val inp = object : InputStream() {
            override fun read(): Int = throw java.net.SocketTimeoutException("scripted")
            override fun available(): Int = 0
        }
        override fun isClosed() = closed
        override fun close() { closed = true; closeGate?.await(20, TimeUnit.SECONDS) }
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

    @Test fun aStalledCloseDuringWarmHandoffDoesNotBlockOtherHosts() {
        val closeGate = CountDownLatch(1)
        val connectGate = CountDownLatch(1)
        val warmSock = FakeSsl(closeGate)
        val calls = AtomicInteger()
        val pool = object : OriginPool(protect = {}) {
            override fun connect(host: String, port: Int): SSLSocket {
                if (calls.incrementAndGet() == 1) { connectGate.await(20, TimeUnit.SECONDS); return warmSock }
                return FakeSsl()
            }
        }
        pool.warm("h1.example")   /* idle empty, so the warm-up starts and blocks inside connect */
        /* the host's deque fills while the warm-up is still connecting */
        repeat(OriginPool.MAX_IDLE_PER_HOST) { pool.giveBack("h1.example", FakeSsl()) }
        assertEquals(OriginPool.MAX_IDLE_PER_HOST, pool.idleCount())
        connectGate.countDown()   /* the warm-up finishes; its socket no longer fits and is dropped, then closed */
        /* while that close is stalled, the OLD code still holds the pool lock: this borrow never gets past it */
        val done = CountDownLatch(1)
        val t = Thread {
            val (s, _) = pool.borrow("h2.example", 443)
            s.close()
            done.countDown()
        }
        t.isDaemon = true
        t.start()
        assertTrue("a borrow of another host proceeds while a dropped warm socket is being closed", done.await(5, TimeUnit.SECONDS))
        closeGate.countDown()
    }
}
