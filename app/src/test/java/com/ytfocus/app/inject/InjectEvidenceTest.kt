package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

class InjectEvidenceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val min = 60_000L
    private fun t() = InjectEvidence.Tracker()

    @Test fun freshTrackerHasNothingAndNoWarning() {
        val s = t().snapshot(10 * min)
        assertEquals(0, s.pages); assertEquals(0, s.connects); assertFalse(s.warn)
    }
    @Test fun pagesAreCountedWithTheTimeOfTheLastOne() {
        val k = t(); k.pageInjected(1_000); k.pageInjected(9_000)
        val s = k.snapshot(10_000)
        assertEquals(2, s.pages); assertEquals(9_000L, s.lastPageAt); assertFalse(s.warn)
    }
    @Test fun trafficWithoutAnyInjectedPageWarnsAfterFiveMinutes() {
        val k = t(); repeat(3) { k.youtubeConnect(it * 1_000L) }
        assertFalse("not yet: under 5 min since the first connect", k.snapshot(4 * min + 59_000).warn)
        assertTrue(k.snapshot(5 * min).warn)
    }
    @Test fun fewerThanThreeConnectsNeverWarn() {
        val k = t(); k.youtubeConnect(0); k.youtubeConnect(1_000)
        assertFalse(k.snapshot(30 * min).warn)
    }
    @Test fun oneInjectedPageClearsTheWarning() {
        val k = t(); repeat(5) { k.youtubeConnect(it * 1_000L) }
        assertTrue(k.snapshot(6 * min).warn)
        k.pageInjected(6 * min)
        assertFalse(k.snapshot(7 * min).warn)
    }
    @Test fun resetStartsANewRun() {
        val k = t(); repeat(5) { k.youtubeConnect(0) }; k.pageInjected(1)
        k.reset()
        val s = k.snapshot(20 * min)
        assertEquals(0, s.pages); assertEquals(0, s.connects); assertFalse(s.warn)
    }
    @Test fun quicDropsAndCanaryAreReportedAndClearedByReset() {
        val k = t(); k.quicDropped(1); k.quicDropped(2); k.canaryFired(5)
        val s = k.snapshot(10)
        assertEquals(2, s.quicDropped); assertTrue(s.canary)
        k.reset()
        val z = k.snapshot(10)
        assertEquals(0, z.quicDropped); assertFalse(z.canary)
    }
    @Test fun proxyThreadsAndTheUiReaderDoNotLoseCountsOrSeeATornSnapshot() {
        val k = t()
        val writers = (0 until 8).map { Thread { repeat(2_000) { k.pageInjected(7L); k.youtubeConnect(7L); k.quicDropped(it % 100) } } }
        val torn = java.util.concurrent.atomic.AtomicInteger()
        val reader = Thread { repeat(5_000) { val s = k.snapshot(10 * min); if (s.pages == 0 && s.lastPageAt != 0L) torn.incrementAndGet(); if (s.pages > 0 && s.warn) torn.incrementAndGet() } }
        (writers + reader).forEach { it.start() }
        (writers + reader).forEach { it.join(60_000) }
        val s = k.snapshot(10 * min)
        assertEquals(16_000, s.pages); assertEquals(16_000, s.connects); assertEquals(100, s.quicDropped)
        assertEquals("a snapshot paired pages with the wrong time or warned with pages > 0", 0, torn.get())
    }
    @Test fun quicCountIsPerDistinctAddress() {
        val k = t(); repeat(500) { k.quicDropped(42) }; k.quicDropped(43)
        assertEquals(2, k.snapshot(0).quicDropped)
    }
    @Test fun quicCountIsCapped() {
        val k = t(); repeat(InjectEvidence.QUIC_IP_CAP + 100) { k.quicDropped(it) }
        assertEquals(InjectEvidence.QUIC_IP_CAP, k.snapshot(0).quicDropped)
    }
    @Test fun canaryClearsWhenThePageMatchesAgain() {
        val k = t(); k.canaryFired(1_000)
        assertTrue(k.snapshot(2_000).canary)
        k.canaryCleared()
        assertFalse(k.snapshot(2_000).canary)
    }
    @Test fun canaryExpiresAfterTenMinutes() {
        val k = t(); k.canaryFired(1_000)
        assertTrue(k.snapshot(1_000 + InjectEvidence.CANARY_TTL_MS - 1).canary)
        assertFalse(k.snapshot(1_000 + InjectEvidence.CANARY_TTL_MS).canary)
    }
    @Test fun filteredJsonCountsAsEvidenceSoASpaSessionDoesNotWarn() {
        val k = t(); repeat(4) { k.youtubeConnect(0) }
        assertTrue(k.snapshot(6 * min).warn)
        k.jsonFiltered()
        val s = k.snapshot(6 * min)
        assertFalse(s.warn); assertEquals(1, s.jsons); assertEquals(0, s.pages)
    }
    @Test fun onlyTopLevelDocumentsCountAsPages() {
        assertTrue(InjectEvidence.countsAsPage("document")); assertTrue(InjectEvidence.countsAsPage("Document")); assertTrue(InjectEvidence.countsAsPage(null))
        assertFalse(InjectEvidence.countsAsPage("iframe")); assertFalse(InjectEvidence.countsAsPage("embed")); assertFalse(InjectEvidence.countsAsPage("serviceworker")); assertFalse(InjectEvidence.countsAsPage("empty"))
    }
    @Test fun canaryBeaconNeedsAPostFromATargetPage() {
        val target = { h: String -> h == "m.youtube.com" || h == "www.youtube.com" }
        assertTrue(InjectEvidence.canaryAccepted("POST", "https://m.youtube.com/results?search_query=x", target))
        assertTrue(InjectEvidence.canaryAccepted("post", "https://www.youtube.com:443/", target))
        assertFalse(InjectEvidence.canaryAccepted("GET", "https://m.youtube.com/", target))
        assertFalse(InjectEvidence.canaryAccepted("POST", null, target))
        assertFalse(InjectEvidence.canaryAccepted("POST", "https://evil.example/m.youtube.com/", target))
        assertFalse(InjectEvidence.canaryAccepted("POST", "http://m.youtube.com/", target))
    }
    private val everything = InjectEvidence.Snapshot(pages = 5, lastPageAt = 1, connects = 9, warn = true, quicDropped = 3, canary = true, jsons = 2)
    @Test fun homeShowsNoEvidenceLineWhileTheFilterIsOff() {
        assertTrue(InjectEvidence.notes(false, everything).isEmpty())
        assertTrue(InjectEvidence.notes(false, InjectEvidence.Snapshot(0, 0, 0, false)).isEmpty())
    }
    @Test fun homeNeverShowsTheNoPageWarningAndThePageCountTogether() {
        val n = InjectEvidence.notes(true, everything)
        assertTrue(InjectEvidence.Note.NO_PAGES in n); assertFalse(InjectEvidence.Note.PAGES in n)
        assertTrue(InjectEvidence.Note.CANARY in n); assertTrue(InjectEvidence.Note.QUIC in n)
        assertEquals(setOf(InjectEvidence.Note.PAGES), InjectEvidence.notes(true, InjectEvidence.Snapshot(2, 1, 1, false)))
    }
    @Test fun runningWithNothingToSayShowsNothing() = assertTrue(InjectEvidence.notes(true, InjectEvidence.Snapshot(0, 0, 0, false)).isEmpty())
}
