package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

/* lane/ytf-mem2: what a rewrite charges to the budget, and the growth rule of BodyHold. Pure. UNRUN. */
class JsonChargeTest {
    @get:org.junit.Rule val proxyStateRule = ProxyStateRule()   /* test-reliability2: BodyBudget.LIMIT is process-wide; the rule restores it (and keeps the timeout) even when an earlier class leaked it */
    @Test fun jsonChargesTwelveTimesHtmlEight() {
        assertEquals(12L * 1000 + 1000, Http1.plainCharge(json = true, size = 1000, sameAsRaw = false))
        assertEquals(8L * 1000 + 1000, Http1.plainCharge(json = false, size = 1000, sameAsRaw = false))
        assertEquals("the raw copy is not charged twice", 12L * 1000, Http1.plainCharge(true, 1000, true))
    }

    @Test fun growthIsChargedAndRefusedWhenTheBudgetIsFull() {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 10_000
            val a = BodyHold(); val b = BodyHold()
            assertTrue(a.take(6_000))
            assertTrue("b fits", b.growOrAlone(4_000))
            assertFalse("b is not alone and the budget is full: refused, nothing charged", b.growOrAlone(1))
            b.all(); assertTrue("a is alone now: a lone flow may exceed", a.growOrAlone(50_000))
            a.all(); assertEquals(0L, BodyBudget.inUse())
        } finally { BodyBudget.LIMIT = old }
    }

    @Test fun aRefusalIsCounted() {
        val old = BodyBudget.LIMIT
        try {
            BodyBudget.LIMIT = 100
            val a = BodyHold(); val b = BodyHold(); a.take(90)
            val s = BodyBudget.skips.get()
            assertFalse(b.growOrAlone(50)); assertEquals(s + 1, BodyBudget.skips.get())
            a.all(); b.all()
        } finally { BodyBudget.LIMIT = old }
    }

    private fun gz(n: Int): ByteArray { val o = java.io.ByteArrayOutputStream(); java.util.zip.GZIPOutputStream(o).use { it.write(ByteArray(n) { 'a'.code.toByte() }) }; return o.toByteArray() }

    @Test fun gzipDecodeStopsWhenTheCallbackRefuses() {
        val g = gz(200_000)
        assertEquals(200_000, Http1.decodeForRewrite("gzip", g)!!.size)
        var calls = 0
        assertNull("a refusal (exception from the growth callback) ends the decode: null = pass the compressed body through", Http1.decodeForRewrite("gzip", g, { calls++; throw java.io.IOException("refused") }))
        assertTrue("the callback was asked", calls > 0)
    }

    @Test fun gzipDecodeRespectsTheCapPassedIn() {
        val g = gz(200_000)
        assertNull(Http1.decodeForRewrite("gzip", g, {}, 100_000L))
        assertEquals("decoded to the full 200000 bytes, not just non-null", 200_000, Http1.decodeForRewrite("gzip", g, {}, 300_000L)!!.size)
    }

    @Test fun jsonCapIsFourMiBHtmlIsSix() {
        assertEquals(4 * 1024 * 1024, Http1.MAX_REWRITE_JSON); assertEquals(6 * 1024 * 1024, Http1.MAX_REWRITE)
    }
}
