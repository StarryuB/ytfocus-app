package com.ytfocus.app.proxy

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import org.junit.Assert.*
import org.junit.Test

/**
 * A request claims the warm-up connection and waits for it. If it gives up (the wait is shortened here from 16 s to 200 ms through warmWaitMs), the warm-up socket
 * that finishes later has no taker: it must be closed, not left holding a file descriptor. Unconnected SSLSockets stand in for the origin sockets.
 * NOT COMPILED, NOT RUN by the author; without the fix in borrow() the last assertion is the one that fails.
 */
class OriginPoolLateWarmTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun sslSock(): SSLSocket = SSLSocketFactory.getDefault().createSocket() as SSLSocket

    @Test fun aWarmSocketThatFinishesAfterTheBorrowerGaveUpIsClosed() {
        val late = sslSock(); val own = sslSock()
        val entered = CountDownLatch(1); val release = CountDownLatch(1); val calls = AtomicInteger()
        val pool = object : OriginPool(protect = {}) {
            override fun connect(rawHost: String, port: Int): SSLSocket {
                if (calls.incrementAndGet() == 1) { entered.countDown(); release.await(20, TimeUnit.SECONDS); return late }
                return own
            }
        }
        pool.warmWaitMs = 200
        pool.warm("h.example")
        assertTrue("the warm-up connect started", entered.await(5, TimeUnit.SECONDS))
        val (s, pooled) = pool.borrow("h.example", 443)
        assertSame("the borrower connected on its own after the short wait", own, s); assertFalse(pooled)
        assertFalse("still open while the warm-up is blocked", late.isClosed)
        release.countDown()
        val end = System.currentTimeMillis() + 5_000
        while (!late.isClosed && System.currentTimeMillis() < end) Thread.sleep(10)
        assertTrue("the late warm-up socket was closed", late.isClosed)
        own.close()
    }

    /* The warm-up must not finish before the borrower claims it. CI run 48347248494 lost that race: the warm thread handed the socket back
       as idle first (nobody had claimed it yet), giveBack() closed it as unsolicited, and the borrower then connected on its own - which this
       fake answers with the same stub, so assertSame() passed and the socket was already closed. The release now waits (bounded) until the
       borrower is blocked waiting for the warm-up, so the socket arrives in time by construction, not by scheduling luck. */
    @Test fun aWarmSocketThatArrivesInTimeIsUsedAndNotClosed() {
        val warm = sslSock()
        val started = CountDownLatch(1); val release = CountDownLatch(1)
        val pool = object : OriginPool(protect = {}) {
            override fun connect(rawHost: String, port: Int): SSLSocket { started.countDown(); release.await(20, TimeUnit.SECONDS); return warm }
        }
        pool.warmWaitMs = 5_000
        pool.warm("h.example")
        assertTrue("the warm-up connect started", started.await(5, TimeUnit.SECONDS))
        val borrower = Thread.currentThread()
        val waiting = AtomicBoolean(false)
        Thread {
            val end = System.currentTimeMillis() + 5_000
            while (System.currentTimeMillis() < end) {
                val st = borrower.state
                if (st == Thread.State.TIMED_WAITING || st == Thread.State.WAITING) { waiting.set(true); break }
                Thread.sleep(1)
            }
            release.countDown()
        }.apply { isDaemon = true; name = "ytf-test-release" }.start()
        val (s, _) = pool.borrow("h.example", 443)
        assertTrue("the borrower was blocked waiting for the warm-up before it was released", waiting.get())
        assertSame(warm, s); assertFalse(warm.isClosed); warm.close()
    }
}
