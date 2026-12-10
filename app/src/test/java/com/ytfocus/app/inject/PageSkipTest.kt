package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/outcome-filtered. Pages (HTML documents) that went through UNFILTERED are counted (Tracker.pageSkipped, Snapshot.pageSkipped),
 * and embedded ytInitialData that could not be filtered counts as a skipped JSON. NO_PAGES (pages == 0 && jsons == 0) stays as it is.
 * RED: Tracker.pageSkipped, Snapshot.pageSkipped, Note.PAGE_SKIPPED, PageInjector.filterEmbeddedCounted do not exist (compile error).
 * SYNTHETIC, NOT run (gradle paused).
 */
class PageSkipTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun page(json: String) = "<html><head></head><body><script>var ytInitialData = $json;</script></body></html>"
    private fun run(html: String): Pair<String, Int> { var n = 0; val o = PageInjector.filterEmbeddedCounted(html, false) { n++ }; return o to n }

    @Test fun trackerCountsPageSkipsAndResets() {
        val k = InjectEvidence.Tracker()
        assertEquals(0, k.snapshot(0).pageSkipped)
        k.pageSkipped(); k.pageSkipped(); k.pageSkipped()
        val s = k.snapshot(0); assertEquals(3, s.pageSkipped); assertEquals("a skipped page is not an injected page", 0, s.pages)
        k.reset(); assertEquals(0, k.snapshot(0).pageSkipped)
    }
    @Test fun aSkippedPageIsNotEvidenceAndDoesNotSilenceNoPages() {
        val k = InjectEvidence.Tracker(); repeat(4) { k.youtubeConnect(0) }
        k.pageSkipped()
        val s = k.snapshot(6 * 60_000L)
        assertTrue("pages == 0 && jsons == 0 still warns", s.warn)
        assertEquals(setOf(InjectEvidence.Note.NO_PAGES, InjectEvidence.Note.PAGE_SKIPPED), InjectEvidence.notes(true, s))
    }
    @Test fun notesAreHiddenAtZeroAndWhileStopped() {
        assertFalse(InjectEvidence.Note.PAGE_SKIPPED in InjectEvidence.notes(true, InjectEvidence.Snapshot(1, 1, 1, false)))
        assertTrue(InjectEvidence.notes(false, InjectEvidence.Snapshot(0, 0, 0, false, pageSkipped = 2)).isEmpty())
    }

    @Test fun embeddedDataThatIsFilteredIsNotASkip() {
        cfg()
        val (out, n) = run(page("""{"contents":[${vr("badword")},${vr("ok")}]}"""))
        assertEquals(0, n); assertFalse(out.contains("badword")); assertTrue(out.contains("ok"))
    }
    @Test fun embeddedDataTooDeepIsASkipAndStaysUntouched() {
        cfg()
        val deep = "{\"w\":".repeat(250) + """{"contents":[${vr("badword")}]}""" + "}".repeat(250)
        val h = page(deep); val (out, n) = run(h)
        assertEquals(1, n); assertEquals(h, out)
    }
    @Test fun ytInitialDataThatIsNotAnAssignmentOrIsCutOffIsASkip() {
        cfg()
        assertEquals("mentioned, never assigned: a mere mention is not a skip (EmbeddedSkipTest E7)", 0, run("<html><head></head><body><script>f('ytInitialData')</script></body></html>").second)
        assertEquals("body cut inside the JSON", 1, run("<html><head></head><body><script>var ytInitialData = {\"contents\":[{\"a\":").second)
    }
    @Test fun noEmbeddedDataAtAllIsNotASkip() {
        cfg()
        assertEquals(0, run("<html><head></head><body>hello</body></html>").second)
    }
    @Test fun filterOffNeverCountsEmbeddedData() {
        FilterConfig.update(Config(hideShorts = false, hidePlaylist = false, hideMixes = false))
        assertEquals(0, run(page("{}")).second)
    }
}
