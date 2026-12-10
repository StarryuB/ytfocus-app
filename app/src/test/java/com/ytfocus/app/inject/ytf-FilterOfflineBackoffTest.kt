package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/* Offline: every page load used to trigger up to 3 fetches, because lastChecked was only written on success. */
class FilterOfflineBackoffTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private class Counting : FilterFetcher {
        var calls = 0
        override fun get(url: String, etag: String?): FilterFetcher.R { calls++; return FilterFetcher.R.Fail }
    }
    private val cur = FilterList(0, "", "{}", emptyList())
    private val hour = 60L * 60 * 1000

    @Test fun offlineAttemptIsNotRepeatedWithinAnHour() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = Counting()
        val t0 = 1_000_000_000_000L
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, f, t0, false) {})
        val first = f.calls
        assertTrue(first > 0)
        assertEquals(FilterUpdater.Outcome.SKIPPED, FilterUpdater.update(cur, s, f, t0 + 30 * 60 * 1000, false) {})
        assertEquals("no fetch inside the hour", first, f.calls)
    }

    @Test fun retriesAfterAnHour() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = Counting()
        val t0 = 1_000_000_000_000L
        FilterUpdater.update(cur, s, f, t0, false) {}
        val first = f.calls
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, f, t0 + hour + 1000, false) {})
        assertTrue(f.calls > first)
    }

    @Test fun forceStillIgnoresTheBackoff() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = Counting()
        val t0 = 1_000_000_000_000L
        FilterUpdater.update(cur, s, f, t0, false) {}
        val first = f.calls
        FilterUpdater.update(cur, s, f, t0 + 1000, true) {}
        assertTrue(f.calls > first)
    }
}
