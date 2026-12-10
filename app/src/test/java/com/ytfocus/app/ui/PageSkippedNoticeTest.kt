package com.ytfocus.app.ui

import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.PrivateDnsMode
import org.junit.Assert.*
import org.junit.Test

/** lane/outcome-filtered. Status page line for pages shown without filtering. RED: HomeNotice.PAGE_SKIPPED / pageSkipped argument do not exist. NOT run. */
class PageSkippedNoticeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun snap(page: Int = 0, json: Int = 0, pages: Int = 0, warn: Boolean = false) =
        InjectEvidence.Snapshot(pages, 1, 1, warn, skipped = json, pageSkipped = page)
    private fun all(s: InjectEvidence.Snapshot, running: Boolean = true) = homeEvidenceNotices(running, s, PrivateDnsMode.OFF, CaNote.NONE)

    @Test fun hiddenAtZeroAndWhenStopped() {
        assertTrue(all(snap()).isEmpty()); assertTrue(all(snap(page = 3), running = false).isEmpty())
    }
    @Test fun orderIsPagesFilteredThenPageSkippedThenJsonSkipped() {
        assertEquals(listOf(HomeNotice.PAGES_FILTERED, HomeNotice.PAGE_SKIPPED, HomeNotice.JSON_SKIPPED), all(snap(page = 2, json = 4, pages = 5)))
    }
    @Test fun neverTheSingleHomeLine() {
        assertNull(homeLineNotice(all(snap(page = 2))))
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(all(snap(page = 2, warn = true))))
    }
}
