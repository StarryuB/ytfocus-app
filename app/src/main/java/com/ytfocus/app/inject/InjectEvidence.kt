package com.ytfocus.app.inject

/** Proof that filtering really happens: how many top-level pages got the payload, how many JSON answers were filtered, when the
 *  last page was injected, and a warning when YouTube traffic goes through the proxy for a while and nothing was rewritten.
 *  Pure logic (clock passed in) so every rule is JVM-testable. */
object InjectEvidence {
    /** WARN_AFTER_MS after the first YouTube connection, with at least WARN_MIN_CONNECTS of them and no injected page and no filtered JSON. */
    const val WARN_AFTER_MS = 5 * 60_000L
    const val WARN_MIN_CONNECTS = 3
    /** A canary report older than this is forgotten (a SPA never reloads, so nothing else would clear it). */
    const val CANARY_TTL_MS = 10 * 60_000L
    /** A selector-health report older than this is forgotten (same reason as the canary: a SPA never reloads). */
    const val HEALTH_TTL_MS = 30 * 60_000L
    /** A filter-list selector audit older than this is forgotten (a SPA never reloads, so nothing else would clear it). */
    const val SEL_AUDIT_TTL_MS = 30 * 60_000L
    /** More than this share of the filter list matching nothing is worth a line on the Status page. */
    const val SEL_STALE_RATIO = 0.3
    /** The selector groups the page script reports. Anything else in a beacon is ignored, so a foreign page cannot fill the ledger. */
    val HEALTH_GROUPS: Set<String> = linkedSetOf("containers", "title", "channel", "shortsLink", "searchCards", "comments", "watchChannel")
    /** At most this many distinct YouTube addresses are remembered for the QUIC count. */
    const val QUIC_IP_CAP = 512
    /** This many blind fallbacks with nothing rewritten warn at once, without waiting WARN_AFTER_MS. */
    const val BLIND_WARN = 3

    data class Snapshot(val pages: Int, val lastPageAt: Long, val connects: Int, val warn: Boolean, val quicDropped: Int = 0, val canary: Boolean = false, val jsons: Int = 0, val skipped: Int = 0, val pageSkipped: Int = 0, val dohBlocked: Int = 0, val healthDrift: Int = 0, val selDead: Int = 0, val selTotal: Int = 0)

    /** What one selector group matched on the last page that reported it. [primary] is the group's own selectors, [chosen] what a
     *  structural fallback found when they matched nothing. */
    data class Health(val group: String, val primary: Int, val chosen: Int, val at: Long)

    enum class Note { NO_PAGES, PAGES, CANARY, QUIC, SKIPPED, PAGE_SKIPPED, DOH_BLOCKED, SEL_STALE }

    /** The filter list no longer fits the page: more than [SEL_STALE_RATIO] of its selectors matched nothing. */
    fun selStale(s: Snapshot): Boolean = s.selDead > 0

    /** Which evidence lines Home shows. Nothing at all while the filter is off, whatever the counters still hold from the last run. */
    fun notes(running: Boolean, s: Snapshot): Set<Note> {
        if (!running) return emptySet()
        val out = linkedSetOf<Note>()
        if (s.warn) out += Note.NO_PAGES else if (s.pages > 0) out += Note.PAGES
        if (s.canary) out += Note.CANARY
        if (s.quicDropped > 0) out += Note.QUIC
        if (s.skipped > 0) out += Note.SKIPPED
        if (s.pageSkipped > 0) out += Note.PAGE_SKIPPED
        if (s.dohBlocked > 0) out += Note.DOH_BLOCKED
        if (selStale(s)) out += Note.SEL_STALE
        return out
    }

    /** Sec-Fetch-Dest of the request: only a top-level document counts as a page. Absent header (old browser) counts; iframe, embed, serviceworker... do not. */
    /** A page counts as SKIPPED (a user-visible alarm) only when the browser said it is a top-level document: an absent header proves nothing. */
    fun skipCountsAsPage(secFetchDest: String?): Boolean = secFetchDest != null && secFetchDest.trim().equals("document", ignoreCase = true)
    fun countsAsPage(secFetchDest: String?): Boolean = secFetchDest == null || secFetchDest.trim().equals("document", ignoreCase = true)

    /** The canary beacon is only taken from a POST whose Referer is one of our target pages (an injected page), never from a foreign origin. */
    fun canaryAccepted(method: String, referer: String?, isTarget: (String) -> Boolean): Boolean {
        if (!method.equals("POST", ignoreCase = true) || referer == null) return false
        if (!referer.startsWith("https://")) return false
        val host = referer.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
        return host.isNotEmpty() && isTarget(host)
    }

    class Tracker {
        private var pages = 0
        private var jsons = 0
        private var skips = 0
        private var pageSkips = 0
        private var lastPageAt = 0L
        private var connects = 0
        private var firstConnectAt = 0L
        private val quicIps = HashSet<Int>()
        private var canaryAt = 0L
        private var blind = 0
        private val health = LinkedHashMap<String, Health>()
        private var selDead = 0
        private var selTotal = 0
        private var selAt = 0L
        /** Counters stop at Int.MAX_VALUE: a wrap to a negative number would hide a line, or switch the "no pages" warning back on. */
        private fun inc(v: Int): Int = if (v == Int.MAX_VALUE) v else v + 1

        @Synchronized fun pageInjected(now: Long) { pages = inc(pages); lastPageAt = now }
        /** A youtubei answer that went through the JSON filter (a SPA page after the first one is only JSON). */
        @Synchronized fun jsonFiltered() { jsons = inc(jsons) }
        /** A youtubei JSON answer that went through UNFILTERED (too deep, did not parse, too big, budget, br/zstd/corrupt gzip). Not evidence; only a count. */
        @Synchronized fun jsonSkipped() { skips = inc(skips) }
        /** A top-level HTML page that was shown WITHOUT the injection / data filter (unknown encoding, no budget, too big, processor left it as it was). */
        @Synchronized fun pageSkipped() { pageSkips = inc(pageSkips) }
        @Synchronized fun youtubeConnect(now: Long) { if (connects == 0) firstConnectAt = now; connects = inc(connects) }
        /** A QUIC (UDP 443) packet to a YouTube address answered with ICMP unreachable so the browser falls back to TCP. Counted per distinct address. */
        @Synchronized fun quicDropped(dstIp: Int) { if (quicIps.size < QUIC_IP_CAP) quicIps.add(dstIp) }
        /** The page script saw feed videos but no card matched any container selector on several sweeps in a row. */
        @Synchronized fun canaryFired(now: Long) { canaryAt = now }
        /** The page script saw feed cards matching the selectors again: the earlier report was a false alarm or the markup came back. */
        @Synchronized fun canaryCleared() { canaryAt = 0L }
        /** The page script reported what one selector group matched. The newest row per group wins. */
        @Synchronized fun healthReported(group: String, primary: Int, chosen: Int, now: Long) {
            if (group !in HEALTH_GROUPS) return
            health[group] = Health(group, primary, chosen, now)
        }
        /** The page script audited the filter list: how many of its selectors matched nothing on the page. */
        @Synchronized fun selectorAudit(dead: Int, total: Int, now: Long) { selDead = dead; selTotal = total; selAt = now }
        /** The last audit is still fresh (a stale one is not evidence about the page in front of the user). */
        @Synchronized fun selFresh(now: Long): Boolean = selAt != 0L && now - selAt < SEL_AUDIT_TTL_MS
        /** Groups still at 0 (YouTube renamed the markup) inside HEALTH_TTL_MS. */
        @Synchronized fun healthDrift(now: Long): List<Health> {
            val out = ArrayList<Health>(health.size)
            for (h in health.values) if (h.primary == 0 && now - h.at < HEALTH_TTL_MS) out.add(h)
            return out
        }
        /** A YouTube connection that was passed through blind (certificate could not be made): fail-open, but it must show in the evidence. */
        @Synchronized fun blindFallback(now: Long) { blind++ }
        @Synchronized fun reset() { pages = 0; jsons = 0; skips = 0; pageSkips = 0; lastPageAt = 0L; connects = 0; firstConnectAt = 0L; quicIps.clear(); canaryAt = 0L; blind = 0; health.clear(); selDead = 0; selTotal = 0; selAt = 0L; SelectorHealth.FilterListAudit.reset(); com.ytfocus.app.vpn.DohBlock.reset() }
        @Synchronized fun snapshot(now: Long): Snapshot = Snapshot(
            pages, lastPageAt, connects,
            warn = pages == 0 && jsons == 0 && ((connects >= WARN_MIN_CONNECTS && now - firstConnectAt >= WARN_AFTER_MS) || blind >= BLIND_WARN),
            quicDropped = quicIps.size,
            /* a group the page script reports at 0 is the same news as the canary: YouTube changed its markup and some cards go through */
            /* every group except comments: comments load lazily and no capture has them rendered, so a comments report at 0 is not
               evidence of a YouTube change and must not raise the Home line */
            canary = (canaryAt != 0L && now - canaryAt < CANARY_TTL_MS) || healthDrift(now).any { it.group != "comments" },
            jsons = jsons,
            skipped = skips,
            pageSkipped = pageSkips,
            dohBlocked = com.ytfocus.app.vpn.DohBlock.refusedCount,
            healthDrift = healthDrift(now).size,
            selDead = if (selFresh(now)) selDead else 0,
            selTotal = if (selFresh(now)) selTotal else 0,
        )
    }

    /** The one tracker the proxy feeds and Home reads. Reset when the VPN service starts, so the count is per run. */
    val tracker = Tracker()
}
