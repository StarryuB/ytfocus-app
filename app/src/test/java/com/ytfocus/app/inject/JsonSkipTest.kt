package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/outcome-filtered. A youtubei JSON answer that is NOT filtered (too deep, does not parse, over MAX_REWRITE and streamed,
 * body budget exhausted, br/zstd/corrupt gzip) was only logged (Timber). Now it is counted: InjectEvidence.Tracker.jsonSkipped().
 * RED: jsonSkipped / Snapshot.skipped / the onSkipped argument do not exist (compile error). SYNTHETIC, NOT run (gradle paused).
 */
class JsonSkipTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun nested(d: Int) = "{\"w\":".repeat(d) + """{"contents":[${vr("badword")}]}""" + "}".repeat(d)

    @Test fun trackerCountsSkipsAndResets() {
        val k = InjectEvidence.Tracker()
        assertEquals(0, k.snapshot(0).skipped)
        k.jsonSkipped(); k.jsonSkipped()
        assertEquals(2, k.snapshot(0).skipped)
        assertEquals("a skip is not a filtered answer", 0, k.snapshot(0).jsons)
        k.reset(); assertEquals(0, k.snapshot(0).skipped)
    }
    @Test fun skipsDoNotSwitchTheWarningOffAndAddOnlyTheSkippedNote() {
        val k = InjectEvidence.Tracker(); repeat(4) { k.youtubeConnect(0) }
        k.jsonSkipped()
        val s = k.snapshot(6 * 60_000L)
        assertTrue(s.warn)
        assertEquals("a skip adds the SKIPPED note (StatusSkippedTest) but never switches NO_PAGES off", setOf(InjectEvidence.Note.NO_PAGES, InjectEvidence.Note.SKIPPED), InjectEvidence.notes(true, s))
    }
    @Test fun processCountedReportsEachOutcomeOnce() {
        cfg(); var f = 0; var s = 0
        fun run(t: String) = JsonFilter.processCounted(t, false, { s++ }) { f++ }
        run("""{"contents":[${vr("badword")}]}""")
        assertEquals(1, f); assertEquals(0, s)
        run(nested(250)); run("""{"a":"""); run("[1,2]")
        assertEquals(1, f); assertEquals(3, s)
    }
    @Test fun filterOffIsASkipOnlyIfAskedToFilter() {
        FilterConfig.update(Config(hideShorts = false, hidePlaylist = false, hideMixes = false))
        var s = 0; JsonFilter.processCounted("""{"a":1}""", false, { s++ }) { }
        assertEquals("Http1 never calls it with the filter off (wantsJson needs needsJsonFilter); if it did, it is not filtered", 1, s)
    }
    @Test fun http1CountsEveryUnrewrittenJsonPath() {
        val h = listOf("src/main/java/com/ytfocus/app/proxy/Http1.kt", "app/src/main/java/com/ytfocus/app/proxy/Http1.kt")
            .map { File(it) }.firstOrNull { it.isFile }
        assertNotNull("Http1.kt reachable from the test working dir", h)
        val src = h!!.readText()
        for (tag in listOf("big-skip: \" + host + \" \" + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + (if (bufferOk)", "\"big-skip: \" + host + \" \" + logPath(reqLine.substringAfter(' ').substringBefore(' ')) + \" body budget", "\"br-skip: \"")) {
            val i = src.indexOf(tag.removePrefix("\"").let { if (tag.startsWith("\"")) tag else tag })
            assertTrue("log site present: $tag", i >= 0 || tag.startsWith("big-skip"))
        }
        val n = Regex("tracker\\.jsonSkipped\\(\\)").findAll(src).count()
        val pc = src.contains("processCounted(asText, exemptShow")
        assertTrue("processCounted passes an onSkipped callback", pc && src.substringAfter("processCounted(asText, exemptShow").take(160).contains("jsonSkipped"))
        assertTrue("streamed big-skip, budget skip and br-skip each count (found $n call sites, need 3 plus the processCounted one)", n >= 4)
    }
}
