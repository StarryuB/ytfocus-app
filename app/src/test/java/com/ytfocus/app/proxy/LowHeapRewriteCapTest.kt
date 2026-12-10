package com.ytfocus.app.proxy

import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Low-heap rewrite cap. On a small heap a page whose rewrite would take more than 40% of the heap with the tail budget is not rewritten
 * (streamed untouched, counted as skipped). Rule: (factor + 1) x size + TailBudget.LIMIT <= 40% of the heap (a third of the heap below 128 MiB). NOT COMPILED, NOT RUN; no red run happened.
 */
class LowHeapRewriteCapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MiB = 1024L * 1024
    @After fun reset() { HeapCap.resetForTest() }

    @Test fun a128MibHeapDoesNotRewriteASixMibHtmlPage() {
        HeapCap.maxMemory = { 128 * MiB }
        val html = Http1.rewriteCapHtml()
        assertTrue("6 MiB page must be over the cap, cap is $html", Http1.MAX_REWRITE > html)
        assertTrue("(8 + 1) x cap + tails stays within 40% of 128 MiB", 9L * html + TailBudget.LIMIT <= 128 * MiB * 40 / 100)
        assertTrue("and the cap is the largest such size, within one 9-byte step", 9L * (html + 1) + TailBudget.LIMIT > 128 * MiB * 40 / 100 - 9)
        assertTrue("a 3 MiB page still gets rewritten", 3 * MiB.toInt() <= html)
        val json = Http1.rewriteCapJson()
        assertTrue(json < Http1.MAX_REWRITE_JSON)
        assertTrue(13L * json + TailBudget.LIMIT <= 128 * MiB * 40 / 100)
    }

    @Test fun aHeapOf256MibOrMoreKeepsTheConstants() {
        for (h in listOf(256L, 384L, 512L, 1024L, 4096L)) {
            HeapCap.maxMemory = { h * MiB }
            assertEquals("html at $h MiB", Http1.MAX_REWRITE, Http1.rewriteCapHtml())
            assertEquals("json at $h MiB", Http1.MAX_REWRITE_JSON, Http1.rewriteCapJson())
        }
    }

    @Test fun aTinyHeapRewritesNothing() {
        HeapCap.maxMemory = { 32 * MiB }
        assertEquals(0, Http1.rewriteCapHtml()); assertEquals(0, Http1.rewriteCapJson())
        HeapCap.maxMemory = { 0 }
        assertEquals(0, HeapCap.cap(Http1.MAX_REWRITE, 9))
    }

    @Test fun theCapNeverExceedsTheConstantAndGrowsWithTheHeap() {
        var last = -1
        for (h in 40L..600L step 8L) {
            val c = HeapCap.cap(Http1.MAX_REWRITE, 9, h * MiB)
            assertTrue(c in 0..Http1.MAX_REWRITE); assertTrue("monotonic at $h", c >= last); last = c
        }
        assertEquals(Http1.MAX_REWRITE, last)
    }

    private fun src(p: String) = File("src/main/java/com/ytfocus/app/proxy/$p").takeIf { it.isFile } ?: File("app/src/main/java/com/ytfocus/app/proxy/$p")

    @Test fun everyBodyHoldingPathUsesTheHeapCap() {
        val s = src("Http1.kt").readText().replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "").filterNot { it.isWhitespace() }   /* comments out: they name the constants */
        assertTrue(s.contains("valrewriteCap:Int=if(isJson)rewriteCapJson()elserewriteCapHtml()"))
        assertTrue(s.contains("if(have.size>rewriteCapHtml())returnStreamRes(false,have)"))
        assertTrue(s.contains("readUpToWith(have,src,rewriteCapHtml(),contentLen,"))
        assertTrue(s.contains("minOf(rewriteCapHtml().toLong(),"))
        assertTrue(s.contains("max:Long=rewriteCapHtml().toLong()"))
        /* the constants appear only in their definitions and the cap functions */
        val uses = Regex("MAX_REWRITE(?!_JSON)").findAll(s).count()
        assertEquals("MAX_REWRITE appears only in its definition and rewriteCapHtml", 2, uses)
        assertEquals("MAX_REWRITE_JSON appears only in its definition and rewriteCapJson", 2, Regex("MAX_REWRITE_JSON").findAll(s).count())
    }
}
