package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A published list older than the one we run is not a successful refresh.
 *
 * The published ytfocus-filters list has been version 3 since 2026-12-05 while the 1.1 APK bundles 17 (checked
 * 2026-12-17), so the everyday answer is "signed, valid, older". update() called that UNCHANGED and Filters.refresh
 * stamped a success for it, which refreshed lastSuccess on every check: the 14-day "filters are stale" row - the only
 * signal that the update channel has delivered nothing - could never appear, and the app reported a working channel
 * while the published list had not moved in twelve days.
 */
class FilterStalePublisherTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun sig(t: String) = "sig:" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sig(t) }
    private class Fixed(val r: FilterFetcher.R) : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R = r }
    private val now = 1_800_000_000_000L

    private fun run(current: Int, served: Int, seed: Int? = null): Pair<FilterUpdater.Outcome, FilterList?> {
        val s = FilterStore(tmp.newFolder(), verify)
        if (seed != null) s.save(ver(seed), "\"e$seed\"", sig(ver(seed)))
        var got: FilterList? = null
        val t = ver(served)
        val out = FilterUpdater.update(FilterList.parse(ver(current))!!, s, Fixed(FilterFetcher.R.Ok(t, null, sig(t))), now, true, listOf("u")) { got = it }
        return out to got
    }

    @Test fun aPublisherBehindOurListIsNotASuccessfulRefresh() {
        val (out, got) = run(current = 17, served = 3)
        assertEquals(FilterUpdater.Outcome.STALE, out)
        assertNull("an older list is never applied", got)
        assertFalse("a refresh that delivered nothing is not a success", FilterUpdater.recordsSuccess(out))
    }

    @Test fun aServerHoldingOurOwnVersionIsAWorkingChannel() {
        val (out, got) = run(current = 17, served = 17, seed = 17)
        assertEquals(FilterUpdater.Outcome.UNCHANGED, out)
        assertNull(got)
        assertTrue("the publisher is current, nothing to do", FilterUpdater.recordsSuccess(out))
    }

    @Test fun aNewerListIsStillASuccess() {
        val (out, got) = run(current = 17, served = 18)
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertTrue(FilterUpdater.recordsSuccess(out))
    }

    @Test fun theRefreshThreadStampsSuccessThroughThatRuleOnly() {
        /* the outcome enum is the only thing update() can say; the stamp that feeds the 14-day row is written in refresh() */
        val src = File("src/main/java/com/ytfocus/app/inject/FilterList.kt").readText().replace(Regex("\\s+"), "")
        assertTrue("refresh() must ask recordsSuccess", src.contains("if(FilterUpdater.recordsSuccess(o))s.markSuccess(System.currentTimeMillis())"))
        assertFalse("an inline UPDATED-or-UNCHANGED test would stamp a success for a publisher that is behind",
            src.contains("if(o==FilterUpdater.Outcome.UPDATED||o==FilterUpdater.Outcome.UNCHANGED)s.markSuccess"))
    }
}
