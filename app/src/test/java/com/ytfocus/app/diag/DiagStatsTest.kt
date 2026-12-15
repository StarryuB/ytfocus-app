package com.ytfocus.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/* The counters behind the Diagnostics page: pages, cards hidden (keyword and rules), sweeps and their timing, the last block.
   The script reports per-page totals, so the totals here must grow by the delta only and never go backwards. */
class DiagStatsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val t0 = 1_800_000_000_000L

    private fun r(pl: Int, page: DiagPage = DiagPage.HOME, hd: Int = 0, kw: Int = 0, tg: Int = 0,
                  sw: Int = 0, st: Int = 0, sl: Int = 0, sx: Int = 0, block: DiagBlock? = null, at: Long = t0) =
        DiagReport(page, pl, hd, kw, tg, sw, st, sl, sx, block, at)

    @Test fun nothingReportedReadsAsAnEmptyPage() {
        DiagStats.reset()
        val s = DiagStats.snapshot(t0)
        assertEquals(0, s.pages); assertEquals(0, s.hidden); assertEquals(0, s.sweeps)
        assertNull(s.current); assertNull(s.block); assertEquals(0L, s.startedAt)
    }

    @Test fun aReloadIsANewPageAndARepeatIsNot() {
        DiagStats.reset()
        DiagStats.onReport(r(1), t0)
        DiagStats.onReport(r(1, hd = 3), t0 + 1_000)
        assertEquals(1, DiagStats.snapshot(t0 + 1_000).pages)
        DiagStats.onReport(r(2), t0 + 2_000)
        assertEquals(2, DiagStats.snapshot(t0 + 2_000).pages)
    }

    @Test fun aSpaNavigationCountsAPageToo() {
        DiagStats.reset()
        DiagStats.onReport(r(1, DiagPage.HOME), t0)
        DiagStats.onReport(r(1, DiagPage.SEARCH, hd = 5), t0 + 1_000)
        val s = DiagStats.snapshot(t0 + 1_000)
        assertEquals(2, s.pages)
        assertEquals(5, s.hidden)
        assertEquals(DiagPage.SEARCH, s.current!!.page)
    }

    @Test fun hiddenCardsAddOnlyTheGrowth() {
        DiagStats.reset()
        DiagStats.onReport(r(1, hd = 5, kw = 4, tg = 1), t0)
        DiagStats.onReport(r(1, hd = 12, kw = 9, tg = 3), t0 + 2_000)
        DiagStats.onReport(r(1, hd = 12, kw = 9, tg = 3), t0 + 4_000)   /* the same numbers again: nothing new was hidden */
        var s = DiagStats.snapshot(t0 + 4_000)
        assertEquals(12, s.hidden); assertEquals(9, s.hiddenKeyword); assertEquals(3, s.hiddenToggle)
        /* a page that starts again at 0 after a reload adds nothing, and the next hides add on top */
        DiagStats.onReport(r(2, hd = 0), t0 + 5_000)
        DiagStats.onReport(r(2, hd = 3, kw = 2, tg = 1), t0 + 6_000)
        s = DiagStats.snapshot(t0 + 6_000)
        assertEquals(15, s.hidden); assertEquals(11, s.hiddenKeyword); assertEquals(4, s.hiddenToggle)
        assertEquals(2, s.pages)
    }

    @Test fun theAverageSweepTimeIsWeightedBySweeps() {
        DiagStats.reset()
        DiagStats.onReport(r(1, sw = 10, st = 100, sl = 6, sx = 14), t0)
        DiagStats.onReport(r(1, sw = 10, st = 100), t0 + 1_000)          /* same page, same sweeps: no double count */
        DiagStats.onReport(r(2, sw = 10, st = 300, sl = 9, sx = 30), t0 + 2_000)
        val s = DiagStats.snapshot(t0 + 2_000)
        assertEquals(20, s.sweeps)
        assertEquals(400, 20 * s.avgMs)                                   /* 400 ms over 20 sweeps */
        assertEquals(9, s.lastMs)
        assertEquals(30, s.maxMs)
    }

    @Test fun theNewestBlockWinsAndAnOlderOneDoesNotReplaceIt() {
        DiagStats.reset()
        DiagStats.onReport(r(1, block = DiagBlock("asmr", DiagPage.HOME, t0)), t0)
        DiagStats.onReport(r(1, block = DiagBlock("lofi", DiagPage.SEARCH, t0 + 5_000)), t0 + 5_000)
        DiagStats.onReport(r(1, block = DiagBlock("old", DiagPage.HOME, t0 + 1_000)), t0 + 6_000)
        assertEquals("lofi", DiagStats.snapshot(t0 + 6_000).block!!.keyword)
    }

    @Test fun theSessionStartsAtTheFirstSampleAndResetsWithTheFilter() {
        DiagStats.reset()
        assertEquals(0L, DiagStats.snapshot(t0).startedAt)
        DiagStats.onReport(r(1, hd = 2), t0 + 500)
        assertEquals(t0 + 500, DiagStats.snapshot(t0 + 500).startedAt)
        assertEquals(t0 + 500, DiagStats.snapshot(t0 + 500).updatedAt)
        DiagStats.reset()
        val s = DiagStats.snapshot(t0 + 9_000)
        assertEquals(0, s.pages); assertEquals(0L, s.startedAt); assertNull(s.current)
    }

    @Test fun thePagesBeforeTheCurrentOneAreKeptShort() {
        DiagStats.reset()
        for (i in 1..7) DiagStats.onReport(r(i, DiagPage.SEARCH, hd = i), t0 + i * 1_000L)
        val s = DiagStats.snapshot(t0 + 7_000)
        assertEquals(DiagStats.RECENT_CAP, s.recent.size)
        /* newest last, and the page on screen is not in the list */
        assertEquals(6, s.recent.last().hidden)
        assertEquals(7, s.current!!.hidden)
        DiagStats.reset()
        assertEquals(emptyList<DiagStats.PageStat>(), DiagStats.snapshot(t0).recent)
    }

    @Test fun theCurrentPageRowDescribesThePageTheUserIsOn() {
        DiagStats.reset()
        DiagStats.onReport(r(1, DiagPage.SEARCH, hd = 12, kw = 9, tg = 3, sw = 40, st = 200, sl = 6, sx = 14), t0)
        val c = DiagStats.snapshot(t0).current!!
        assertEquals(DiagPage.SEARCH, c.page)
        assertEquals(12, c.hidden)
        assertEquals(9, c.byKeyword)
        assertEquals(3, c.byToggle)
        assertEquals(40, c.sweeps)
        assertEquals(5, c.avgMs)
        assertEquals(6, c.lastMs)
        assertEquals(14, c.maxMs)
    }
}
