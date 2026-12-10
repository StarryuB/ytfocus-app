package com.ytfocus.app.ui

import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.PrivateDnsMode
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/outcome-filtered. The number of youtubei answers that went through unfiltered (InjectEvidence skipped) is one line on the
 * Status page ("Phản hồi chưa được lọc: N"), hidden at 0, never the single note under Home's button.
 * RED: HomeNotice.JSON_SKIPPED, InjectEvidence.Note.SKIPPED and the homeNotices `skipped` argument do not exist (compile error).
 * SYNTHETIC, NOT run (gradle paused).
 */
class StatusSkippedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun snap(skipped: Int = 0, pages: Int = 0, warn: Boolean = false, quic: Int = 0) =
        InjectEvidence.Snapshot(pages, 1, 1, warn, quicDropped = quic, skipped = skipped)
    private fun all(s: InjectEvidence.Snapshot, running: Boolean = true) =
        homeEvidenceNotices(running, s, PrivateDnsMode.OFF, CaNote.NONE)

    @Test fun hiddenAtZero() {
        assertFalse(InjectEvidence.Note.SKIPPED in InjectEvidence.notes(true, snap(0)))
        assertFalse(HomeNotice.JSON_SKIPPED in all(snap(0)))
    }
    @Test fun shownOnStatusWhenPositiveAndRunning() {
        assertTrue(InjectEvidence.Note.SKIPPED in InjectEvidence.notes(true, snap(3)))
        assertEquals(listOf(HomeNotice.JSON_SKIPPED), all(snap(3)))
        assertTrue("stopped: the old counter is not shown", all(snap(3), running = false).isEmpty())
    }
    @Test fun lastInOrderAndNeverTheHomeLine() {
        val l = all(snap(2, pages = 4, quic = 1))
        assertEquals(listOf(HomeNotice.PAGES_FILTERED, HomeNotice.JSON_SKIPPED), l)
        assertNull("PAGES_FILTERED is Status only since ca0799eb (onHome): no note under the button", homeLineNotice(l))
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(all(snap(2, pages = 4, warn = true))))
        assertNull("alone, it does not become the one note under the button", homeLineNotice(all(snap(2))))
    }
    @Test fun doesNotChangeWarningOrOtherNotes() {
        val w = all(snap(5, warn = true))
        assertEquals(listOf(HomeNotice.NO_PAGES, HomeNotice.JSON_SKIPPED), w)
    }
    @Test fun noteListWithoutSkipsIsAsBefore() {
        assertEquals(listOf(HomeNotice.PAGES_FILTERED), all(snap(0, pages = 2)))
    }
}
