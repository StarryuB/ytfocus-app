package com.ytfocus.app

import com.ytfocus.app.proxy.BodyBudget
import com.ytfocus.app.proxy.Http1
import com.ytfocus.app.proxy.flushCut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.IOException

/** coverage-http1-a: direct tests for the first six Http1 entries of the coverage map (flushSafe, pathOf,
    readStatusLine, readUpTo, resetPeak, rewritableKind). readStatusLine/readUpTo/pathOf went from private to
    internal, visibility only; flushSafe's cut-point decision is lifted out unchanged as flushCut and tested
    directly, with source pins for the write/drop ordering around it. Gzip paths are covered by
    Http1GzipFunctionsTest and are not repeated here. */
class Http1CoverageGapsATest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val flat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt") }

    private fun bis(s: String): BufferedInputStream = BufferedInputStream(ByteArrayInputStream(s.toByteArray(Charsets.US_ASCII)))

    /* ---- pathOf ---- */

    @Test fun pathOf_absoluteAndOriginForm() {
        assertEquals("", Http1.pathOf(null))
        assertEquals("/a/b?x=1", Http1.pathOf("https://example.com/a/b?x=1"))
        assertEquals("/", Http1.pathOf("https://example.com"))
        assertEquals("/", Http1.pathOf("http://h/"))
        assertEquals("/p?q", Http1.pathOf("http://user@h:8080/p?q"))
    }

    @Test fun pathOf_noSchemeReadsAsRoot() {
        /* a target without "://" takes the missing-delimiter branch and reads as the root: pathOf is only fed
           absolute or origin-form targets, so anything else degrading to "/" is the safe answer (lap 50 oracle fix) */
        assertEquals("/", Http1.pathOf("/origin/form"))
        assertEquals("/", Http1.pathOf("example.com/p"))
        assertEquals("/", Http1.pathOf("example.com"))
        assertEquals("/", Http1.pathOf(""))
    }

    /* ---- readStatusLine ---- */

    @Test fun readStatusLine_firstLineWins() {
        assertEquals("HTTP/1.1 200 OK", Http1.readStatusLine(bis("HTTP/1.1 200 OK\r\n\r\n"), Http1.Deadline(60_000)))
        assertEquals("HTTP/1.1 200 OK", Http1.readStatusLine(bis("HTTP/1.1 200 OK\n"), Http1.Deadline(60_000)))
    }

    @Test fun readStatusLine_skipsUpTo8BlankLines() {
        assertEquals("HTTP/1.1 100", Http1.readStatusLine(bis("\r\n\r\nHTTP/1.1 100\r\n"), Http1.Deadline(60_000)))
        val eight = "\r\n".repeat(8) + "HTTP/1.1 200 OK\r\n"
        assertEquals("HTTP/1.1 200 OK", Http1.readStatusLine(bis(eight), Http1.Deadline(60_000)))
    }

    @Test fun readStatusLine_theNinthBlankLineIsAnError() {
        val nine = "\r\n".repeat(9) + "HTTP/1.1 200 OK\r\n"
        try {
            Http1.readStatusLine(bis(nine), Http1.Deadline(60_000))
            fail("9 blank lines must throw")
        } catch (e: IOException) {
            assertEquals("origin sent only blank lines", e.message)
        }
    }

    /* ---- readUpTo ---- */

    @Test fun readUpTo_stopsAtEofBelowTheLimit() {
        assertEquals(0, Http1.readUpTo(ByteArrayInputStream(ByteArray(0)), 100).size)
        assertEquals(10, Http1.readUpTo(ByteArrayInputStream(ByteArray(10) { it.toByte() }), 100).size)
        assertEquals(100, Http1.readUpTo(ByteArrayInputStream(ByteArray(100)), 100).size)
    }

    @Test fun readUpTo_readsLimitPlusOneSoTheCallerSeesOverflow() {
        val out = Http1.readUpTo(ByteArrayInputStream(ByteArray(500) { 7 }), 100)
        assertEquals(101, out.size)
        assertTrue(out.all { it == 7.toByte() })
        assertTrue(flat.contains("while(out.size()<=limit)"))
        assertTrue(flat.contains("limit+1-out.size()"))
    }

    /* ---- rewritableKind ---- */

    @Test fun rewritableKind_apiPathsAreAlwaysRewritable() {
        assertTrue(Http1.rewritableKind("POST /youtubei/v1/browse?key=x HTTP/1.1", listOf("Sec-Fetch-Dest: image")))
        assertTrue(Http1.rewritableKind("GET /complete/search?client=chrome&q=x HTTP/1.1", emptyList()))
    }

    @Test fun rewritableKind_noDestHeaderMeansDocument() {
        assertTrue(Http1.rewritableKind("GET /watch?v=x HTTP/1.1", emptyList()))
        assertTrue(Http1.rewritableKind("GET /watch?v=x HTTP/1.1", listOf("Sec-Fetch-Dest:")))
        assertTrue(Http1.rewritableKind("GET /watch?v=x HTTP/1.1", listOf("Sec-Fetch-Dest: document")))
    }

    @Test fun rewritableKind_passThroughDestsAreNotRewritten() {
        for (d in listOf("script", "style", "image", "font", "audio", "video", "track")) {
            assertFalse(d, Http1.rewritableKind("GET /x HTTP/1.1", listOf("Sec-Fetch-Dest: " + d)))
        }
        assertFalse(Http1.rewritableKind("GET /x HTTP/1.1", listOf("SEC-FETCH-DEST: IMAGE")))
        assertFalse(Http1.rewritableKind("GET /x HTTP/1.1", listOf("Sec-Fetch-Dest:  Script ")))
    }

    /* ---- flushSafe via flushCut, plus ordering pins ---- */

    @Test fun flushCut_nothingSafeWithoutACompleteTag() {
        assertEquals(0, flushCut(""))
        assertEquals(0, flushCut("abc"))
        assertEquals(4, flushCut("<p>x</p>")) // the last '<' opens "</p>": "<p>x" before it is safe to send
        assertEquals(3, flushCut("abc<def"))
    }

    @Test fun flushCut_closedScriptFlushesThroughItsEnd() {
        val s = "x<script>a</script>tail<"
        assertEquals(19, flushCut(s))
        assertEquals("x<script>a</script>", s.substring(0, 19))
    }

    @Test fun flushCut_openScriptStopsBeforeIt() {
        assertEquals(1, flushCut("x<script>abc"))
        // an open script AFTER a closed one still wins over the closed end
        assertEquals(18, flushCut("<script>a</script><script>b"))
        assertEquals(24, flushCut("X<SCRIPT DATA>1</SCRIPT>z")) // case-insensitive; flush through the closed tag end, the trailing "z" stays held
    }

    @Test fun flushSafe_sourceKeepsTheGuardedOrder() {
        assertTrue(flat.contains("if(heldForJson||pass)return"))
        assertTrue(flat.contains("writeChunk(clientOut,raw0,0,gt+1);dropFront(gt+1);headTagDone=true")) // head tag goes out whole, once
        assertTrue(flat.contains("valcut=flushCut(str)"))
        assertTrue(flat.contains("if(cut<=0)return"))
        assertTrue(flat.contains("heldForJson=trueif(k>0){writeChunk(clientOut,raw,0,k)")) // separate lines, no semicolon in flat source; the JSON script stays held, only its prefix leaves
        assertTrue(flat.contains("writeChunk(clientOut,raw,0,cut);dropFront(cut);clientOut.flush()"))
        assertTrue(flat.contains("fundropFront(k:Int){tail.dropFront(k);TailBudget.release(k.toLong());held-=k}")) // sent bytes return their budget
    }

    /* ---- BodyBudget.resetPeak ---- */

    @Test fun resetPeak_reanchorsTheHighWaterMarkAtCurrentUse() {
        BodyBudget.resetForTest()
        try {
            BodyBudget.force(100)
            assertEquals(100, BodyBudget.peak())
            BodyBudget.release(40)
            assertEquals(100, BodyBudget.peak()) // a release does not lower the high-water mark
            BodyBudget.resetPeak()
            assertEquals(60, BodyBudget.peak())
            assertEquals(60, BodyBudget.inUse())
            assertTrue(BodyBudget.tryAcquire(10))
            assertEquals(70, BodyBudget.peak())
            BodyBudget.release(70)
            assertEquals(70, BodyBudget.peak()) // still the mark after everything is released
            BodyBudget.resetPeak()
            assertEquals(0, BodyBudget.peak())
        } finally {
            BodyBudget.resetForTest()
        }
    }
}
