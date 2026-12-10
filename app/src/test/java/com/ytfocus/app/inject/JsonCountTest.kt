package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/outcome-filtered (critique 5 B2). RED: JsonFilter.processCounted does not exist yet (compile error), and the catch-all in
 * processChecked returned filtered=true for text that did not parse. SYNTHETIC, NOT run (gradle paused).
 * Rule: InjectEvidence.tracker.jsonFiltered() may only be called when the filter really ran (Outcome.filtered).
 */
class JsonCountTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun nested(d: Int) = "{\"w\":".repeat(d) + """{"contents":[${vr("badword")},${vr("ok")}]}""" + "}".repeat(d)
    private fun counted(s: String): Pair<String, Int> { var n = 0; val out = JsonFilter.processCounted(s) { n++ }; return out to n }

    @Test fun ordinaryDocumentCountsOnce() {
        cfg()
        val (out, n) = counted("""{"contents":[${vr("badword")},${vr("ok")}]}""")
        assertEquals(1, n); assertFalse(out.contains("badword"))
    }
    @Test fun treeDeeperThan200IsNotCounted() {
        cfg()
        val s = nested(250); val (out, n) = counted(s)
        assertEquals("a too-deep answer was not filtered, so it is no evidence", 0, n); assertSame(s, out)
    }
    @Test fun textThatDoesNotParseIsNotCounted() {
        cfg()
        val s = """{"contents":[{"videoRenderer":{"title":"""   // truncated
        val (out, n) = counted(s)
        assertEquals(0, n); assertSame(s, out)
        assertFalse("processChecked says it did not run", JsonFilter.processChecked(s).filtered)
    }
    @Test fun notAJsonObjectIsNotCounted() {
        cfg()
        assertEquals(0, counted("not json at all Renderer").second)
        assertEquals(0, counted("").second)
    }
    @Test fun anArrayRootIsNotCountedEither() {
        cfg()
        // org.json JSONObject(...) refuses an array root: nothing was filtered
        assertEquals(0, counted("""[${vr("badword")}]""").second)
    }
    @Test fun trackerStaysAtZeroForDeepAndBrokenAnswers() {
        cfg()
        val k = InjectEvidence.Tracker()
        JsonFilter.processCounted(nested(250)) { k.jsonFiltered() }
        JsonFilter.processCounted("""{"a":""") { k.jsonFiltered() }
        k.youtubeConnect(0); repeat(3) { k.youtubeConnect(0) }
        val s = k.snapshot(6 * 60_000L)
        assertEquals(0, s.jsons); assertTrue("warning must stay on when nothing was really filtered", s.warn)
    }
    @Test fun filterOffIsNotCounted() {
        FilterConfig.update(Config(hideShorts = false, hidePlaylist = false, hideMixes = false))
        assertFalse(Config(hideShorts = false, hidePlaylist = false, hideMixes = false).needsJsonFilter())
        val s = """{"contents":[${vr("badword")}]}"""
        assertFalse(JsonFilter.processChecked(s).filtered)
        assertEquals(0, counted(s).second); assertSame(s, JsonFilter.process(s))
    }
}
