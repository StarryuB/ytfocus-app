package com.ytfocus.app.diag

/**
 * What the Diagnostics page shows: pages filtered, cards hidden (keyword and rules), scans and their timing, the current page
 * and the last card a keyword blocked. Fed by the page script's beacons ([DiagReport]) through the proxy, read by the UI.
 *
 * The script reports per-page totals (it counts what it hid on the page it is on), so this keeps a delta per page and adds only
 * the growth: a page that reports 12 after 10 adds 2, and a reload that starts again at 0 adds nothing. That keeps every total
 * monotonic without the script holding a session-wide counter. Pure Kotlin (the clock is passed in), so DiagStatsTest drives it.
 */
object DiagStats {
    data class PageStat(val page: DiagPage, val hidden: Int, val byKeyword: Int, val byToggle: Int, val sweeps: Int, val lastMs: Int, val avgMs: Int, val maxMs: Int)

    data class Snapshot(
        val pages: Int = 0,
        val hidden: Int = 0,
        val hiddenKeyword: Int = 0,
        val hiddenToggle: Int = 0,
        val current: PageStat? = null,
        val sweeps: Int = 0,
        val lastMs: Int = 0,
        val avgMs: Int = 0,
        val maxMs: Int = 0,
        val block: DiagBlock? = null,
        /** The pages before the current one, newest last: "12 hidden on search, 4 on home". Kept short; the log writes it. */
        val recent: List<PageStat> = emptyList(),
        val startedAt: Long = 0L,
        val updatedAt: Long = 0L)

    private var startedAt = 0L
    private var updatedAt = 0L
    private var pages = 0
    private var hidden = 0
    private var hiddenKw = 0
    private var hiddenTg = 0
    private var sweeps = 0
    private var sweepMs = 0
    private var lastMs = 0
    private var maxMs = 0
    private var block: DiagBlock? = null

    /* the page the last report came from, and its counters as of that report (the delta baseline) */
    private var curLoad = -1
    private var curPage = DiagPage.OTHER
    private var curHidden = 0
    private var curKw = 0
    private var curTg = 0
    private var curSweeps = 0
    private var curSweepMs = 0
    private val recent = ArrayList<PageStat>(RECENT_CAP)

    /** How many finished pages the page row remembers. Five is what a bug report reads; more is history nobody asked for. */
    const val RECENT_CAP = 5

    /** Counters stop at [DiagParse.MAX_COUNT]: a wrap to a negative number would show a page as empty. */
    private fun add(a: Int, d: Int): Int = if (a >= DiagParse.MAX_COUNT) a else (a + d).coerceAtMost(DiagParse.MAX_COUNT)

    @Synchronized
    fun onReport(r: DiagReport, now: Long) {
        if (startedAt == 0L) startedAt = now
        if (r.pageLoad != curLoad || r.page != curPage) {
            /* a new page: the one before it is finished, so it goes to the short history, and the delta baseline starts from zero */
            if (curLoad >= 0) { if (recent.size >= RECENT_CAP) recent.removeAt(0); recent.add(stat()) }
            pages++
            curLoad = r.pageLoad
            curPage = r.page
            curHidden = 0; curKw = 0; curTg = 0; curSweeps = 0; curSweepMs = 0
        }
        hidden = add(hidden, (r.hidden - curHidden).coerceAtLeast(0)); curHidden = maxOf(curHidden, r.hidden)
        hiddenKw = add(hiddenKw, (r.hiddenKeyword - curKw).coerceAtLeast(0)); curKw = maxOf(curKw, r.hiddenKeyword)
        hiddenTg = add(hiddenTg, (r.hiddenToggle - curTg).coerceAtLeast(0)); curTg = maxOf(curTg, r.hiddenToggle)
        sweeps = add(sweeps, (r.sweeps - curSweeps).coerceAtLeast(0)); curSweeps = maxOf(curSweeps, r.sweeps)
        sweepMs = add(sweepMs, (r.sweepMs - curSweepMs).coerceAtLeast(0)); curSweepMs = maxOf(curSweepMs, r.sweepMs)
        lastMs = r.lastMs
        if (r.maxMs > maxMs) maxMs = r.maxMs
        r.block?.let { b -> if (block == null || b.at >= block!!.at) block = b }
        updatedAt = now
    }

    private fun stat() = PageStat(
        page = curPage,
        hidden = curHidden,
        byKeyword = curKw,
        byToggle = curTg,
        sweeps = curSweeps,
        lastMs = lastMs,
        avgMs = if (curSweeps > 0) curSweepMs / curSweeps else 0,
        maxMs = maxMs)

    @Synchronized
    fun snapshot(now: Long): Snapshot {
        val cur = if (curLoad < 0) null else stat()
        return Snapshot(
            pages = pages, hidden = hidden, hiddenKeyword = hiddenKw, hiddenToggle = hiddenTg,
            current = cur, sweeps = sweeps, lastMs = lastMs,
            avgMs = if (sweeps > 0) sweepMs / sweeps else 0,
            maxMs = maxMs, block = block, recent = recent.toList(), startedAt = startedAt, updatedAt = updatedAt)
    }

    /** The VPN service starts: the numbers belong to that run, not to the last one. */
    @Synchronized
    fun reset() {
        startedAt = 0L; updatedAt = 0L; pages = 0; hidden = 0; hiddenKw = 0; hiddenTg = 0
        sweeps = 0; sweepMs = 0; lastMs = 0; maxMs = 0; block = null
        curLoad = -1; curPage = DiagPage.OTHER
        curHidden = 0; curKw = 0; curTg = 0; curSweeps = 0; curSweepMs = 0
        recent.clear()
    }
}
