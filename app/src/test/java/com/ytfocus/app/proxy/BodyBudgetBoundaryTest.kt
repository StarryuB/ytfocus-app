package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * lane/outcome-filtered. Boundary of the body budget (BodyBudget.LIMIT, BodyHold.takeOrAlone): many flows at once ask for the
 * same share; only the one that gets it (or is alone) is rewritten, every other one is a skip and BodyBudget.skips counts it.
 * SYNTHETIC unit test of BodyHold, NOT run (gradle paused). takeOrAlone waits 2 x 50 ms before it gives up, so each loser takes ~100 ms.
 */
class BodyBudgetBoundaryTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private var old = 0L
    @Before fun up() { old = BodyBudget.LIMIT; assertEquals("budget idle at start (an earlier test leaked a charge)", 0L, BodyBudget.inUse()) }
    @After fun down() { BodyBudget.LIMIT = old }

    @Test fun anotherHolderMakesTheSecondFlowASkipAndItIsCounted() {
        BodyBudget.LIMIT = 1L shl 20
        val a = BodyHold(); val b = BodyHold()
        val skips0 = BodyBudget.skips.get()
        try {
            assertTrue(a.takeOrAlone(900L * 1024))
            assertFalse("not alone, no room", b.takeOrAlone(900L * 1024))
            assertEquals(skips0 + 1, BodyBudget.skips.get())
            assertEquals("the loser charged nothing", 900L * 1024, BodyBudget.inUse())
        } finally { a.all(); b.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun aLoneFlowIsAlwaysServedEvenAboveTheLimit() {
        BodyBudget.LIMIT = 1L shl 20
        val a = BodyHold(); val skips0 = BodyBudget.skips.get()
        try {
            assertTrue(a.takeOrAlone(5L shl 20))
            assertEquals(skips0, BodyBudget.skips.get())
            assertEquals(5L shl 20, BodyBudget.inUse())
        } finally { a.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
    @Test fun eightConcurrentFlowsOfTheSameSizeOnlyOneGetsIt() {
        BodyBudget.LIMIT = 1L shl 20
        val n = 8; val size = 600L * 1024
        val start = CountDownLatch(1); val tried = CountDownLatch(n); val release = CountDownLatch(1)
        val won = AtomicInteger(); val lost = AtomicInteger()
        val skips0 = BodyBudget.skips.get()
        val ts = (1..n).map {
            thread {
                val h = BodyHold()
                start.await(60, TimeUnit.SECONDS)
                val ok = h.takeOrAlone(size)
                if (ok) won.incrementAndGet() else lost.incrementAndGet()
                tried.countDown()
                release.await(com.ytfocus.app.Slow.ms(10_000), TimeUnit.MILLISECONDS)   /* the winner keeps its charge until every flow has tried */
                h.all()
            }
        }
        start.countDown()
        assertTrue("all flows decided", tried.await(com.ytfocus.app.Slow.ms(15_000), TimeUnit.MILLISECONDS))
        assertEquals("exactly one flow is served", 1, won.get())
        assertEquals(n - 1, lost.get())
        assertEquals("every loser counted once", skips0 + (n - 1), BodyBudget.skips.get())
        assertEquals("only the winner holds anything", size, BodyBudget.inUse())
        release.countDown(); ts.forEach { it.join(com.ytfocus.app.Slow.ms(5_000)) }
        assertEquals("everything given back", 0L, BodyBudget.inUse())
    }
    @Test fun roomAppearingWhileWaitingServesTheWaiter() {
        BodyBudget.LIMIT = 1L shl 20
        val a = BodyHold(); val b = BodyHold()
        assertTrue(a.takeOrAlone(900L * 1024))
        val skips0 = BodyBudget.skips.get()
        var waited = 0
        b.onWait = { waited++; a.all() }   /* the room appears exactly while the waiter is about to wait: no thread, no clock */
        try {
            assertTrue("the waiter gets the room that appears", b.takeOrAlone(900L * 1024))
            assertEquals("it waited once, then took the room", 1, waited)
            assertEquals(skips0, BodyBudget.skips.get())
        } finally { a.all(); b.all() }
        assertEquals(0L, BodyBudget.inUse())
    }
}
