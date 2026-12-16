package com.ytfocus.app.proxy

import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HandshakeCompletedListener
import javax.net.ssl.SSLSession
import javax.net.ssl.SSLSocket
import org.junit.Assert.*
import org.junit.Test

/**
 * warm() handed its finished connection to the pool while still holding the pool lock: when that giveBack drops the
 * socket (the host's idle deque is full) the close - a TLS alert write that can stall on a dead origin - ran under the
 * lock and froze every other host's borrow/giveBack, breaking the rule clear() and sweepIdle() already follow
 * (close outside the lock).
 *
 * Latch-sequenced end to end, no sleeps in the critical order, and every precondition is observed rather than assumed:
 * the test waits for the warm thread to own the first connect, then for the drop-close to have STARTED, and only then
 * starts the borrow. The last assert checks the gate is still closed, so "the close was in progress while the borrow
 * went through" is proven instead of inferred from timing. On code that holds the pool lock across the close, the
 * borrow never returns and this fails.
 */
class OriginPoolWarmLockTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /** A pooled origin socket: no unread bytes; close() reports that it started, then blocks on [closeGate] so a stalled TLS close can be held open. */
    private class FakeSsl(private val closeGate: CountDownLatch? = null, private val closeStarted: CountDownLatch? = null) : SSLSocket() {
        @Volatile var closed = false
        private val inp = object : InputStream() {
            override fun read(): Int = throw java.net.SocketTimeoutException("scripted")
            override fun available(): Int = 0
        }
        override fun isClosed() = closed
        override fun close() { closed = true; closeStarted?.countDown(); closeGate?.await(com.ytfocus.app.Slow.ms(20_000), TimeUnit.MILLISECONDS) }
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
        override fun setEnabledProtocols(s: Array<String>?) {}
        override fun getSession(): SSLSession? = null
        override fun addHandshakeCompletedListener(l: HandshakeCompletedListener?) {}
        override fun removeHandshakeCompletedListener(l: HandshakeCompletedListener?) {}
        override fun startHandshake() {}
        override fun setUseClientMode(m: Boolean) {}
        override fun getUseClientMode() = true
        override fun setNeedClientAuth(n: Boolean) {}
        override fun getNeedClientAuth() = false
        override fun setWantClientAuth(n: Boolean) {}
        override fun getWantClientAuth() = false
        override fun setEnableSessionCreation(f: Boolean) {}
        override fun getEnableSessionCreation() = true
    }

    @Test fun aStalledCloseDuringWarmHandoffDoesNotBlockOtherHosts() {
        val closeGate = CountDownLatch(1)
        val connectGate = CountDownLatch(1)
        val inConnect = CountDownLatch(1)
        val closeStarted = CountDownLatch(1)
        val warmSock = FakeSsl(closeGate, closeStarted)
        val firstConnector = AtomicReference<String>("")
        val calls = AtomicInteger()
        val pool = object : OriginPool(protect = {}) {
            override fun connect(host: String, port: Int): SSLSocket {
                if (calls.incrementAndGet() == 1) {
                    firstConnector.set(Thread.currentThread().name)
                    inConnect.countDown()
                    connectGate.await(com.ytfocus.app.Slow.ms(20_000), TimeUnit.MILLISECONDS)
                    return warmSock
                }
                return FakeSsl()
            }
        }
        pool.warm("h1.example")   /* idle empty, so the warm-up starts and blocks inside connect */
        /* the warm thread must own the first connect before anything else runs: otherwise the test's own borrow would
           take the gated socket and stall on a close that has nothing to do with the pool lock */
        assertTrue("the warm-up must reach connect", inConnect.await(com.ytfocus.app.Slow.ms(20_000), TimeUnit.MILLISECONDS))
        assertTrue("the first connect must come from the warm thread, not the test's borrow (got '${firstConnector.get()}')",
            firstConnector.get().startsWith("ytf-warm"))
        /* the host's deque fills while the warm-up is still connecting */
        repeat(OriginPool.MAX_IDLE_PER_HOST) { pool.giveBack("h1.example", FakeSsl()) }
        assertEquals(OriginPool.MAX_IDLE_PER_HOST, pool.idleCount())
        connectGate.countDown()   /* the warm-up finishes; its socket no longer fits and is dropped, then closed */
        /* the drop-close is now provably in progress, held open by closeGate: only the pool lock can still block a borrow */
        assertTrue("the dropped warm socket must be closed", closeStarted.await(com.ytfocus.app.Slow.ms(20_000), TimeUnit.MILLISECONDS))
        assertEquals("the close must still be stalled on the gate", 1L, closeGate.count)
        val done = CountDownLatch(1)
        val err = AtomicReference<Throwable?>(null)
        val t = Thread {
            try {
                val (s, _) = pool.borrow("h2.example", 443)
                s.close()
            } catch (e: Throwable) {
                err.set(e)
            } finally {
                done.countDown()
            }
        }
        t.isDaemon = true
        t.start()
        /* on code that closes the dropped socket under the pool lock, this borrow never gets past it */
        assertTrue("a borrow of another host proceeds while a dropped warm socket is being closed",
            done.await(com.ytfocus.app.Slow.ms(5_000), TimeUnit.MILLISECONDS))
        assertNull("the borrow of another host must not fail: ${err.get()}", err.get())
        assertEquals("the close must have been in progress the whole time the borrow ran", 1L, closeGate.count)
        closeGate.countDown()
    }
}
