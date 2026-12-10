package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/* A fetcher that throws something other than a handled Exception (heap exhausted while reading a body, a bug) must end as an offline attempt,
   never escape the refresh thread: an uncaught throwable on any thread ends the app process, and the VPN service lives in it. */
class FilterFetchThrowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val cur = FilterList(0, "", "{}", emptyList())
    private val t0 = 1_000_000_000_000L
    private val hour = 60L * 60 * 1000
    private class Throwing(val make: () -> Throwable) : FilterFetcher {
        var calls = 0
        override fun get(url: String, etag: String?): FilterFetcher.R { calls++; throw make() }
    }

    /* RED on base: update() lets the throwable out (test errors). Product gap, not a wrong expectation. */
    @Test fun aRuntimeExceptionFromTheFetcherIsAnOfflineAttempt() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, Throwing { IllegalStateException("bug") }, t0, false) {})
    }
    /* RED on base: same, with an Error. */
    @Test fun aHeapErrorFromTheFetcherIsAnOfflineAttempt() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, Throwing { OutOfMemoryError() }, t0, false) {})
    }
    /* RED on base: the failed attempt must wait the hour, like any offline attempt. */
    @Test fun afterAThrowTheNextAttemptWaitsTheHour() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = Throwing { IllegalStateException("bug") }
        FilterUpdater.update(cur, s, f, t0, false) {}
        val first = f.calls
        assertEquals(FilterUpdater.Outcome.SKIPPED, FilterUpdater.update(cur, s, f, t0 + hour / 2, false) {})
        assertEquals(first, f.calls)
    }
    /* RED on base: the pinned fallback resolves the commit through the fetcher too. */
    @Test fun aThrowingFallbackResolverIsAnOfflineAttempt() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = object : FilterFetcher { override fun get(url: String, etag: String?) = FilterFetcher.R.Fail }
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, f, t0, false, extraUrls = { throw IllegalStateException("resolver") }) {})
    }
    /* RED on base: the background thread has no catch around the whole refresh. */
    @Test fun theRefreshThreadCatchesAnythingThatEscapes() {
        val src = listOf(File("src/main/java/com/ytfocus/app/inject/FilterList.kt"), File("app/src/main/java/com/ytfocus/app/inject/FilterList.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() }
        val body = src.substringAfter("funrefresh(").substringBefore("internalclassResetGuard")
        assertTrue(body.contains("catch(e:Throwable)"))
    }
    /* guard, passes on base */
    @Test fun aFetcherThatFailsNormallyStillIsOffline() {
        val s = FilterStore(tmp.newFolder()) { _, _ -> true }
        val f = object : FilterFetcher { override fun get(url: String, etag: String?) = FilterFetcher.R.Fail }
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, f, t0, false) {})
    }
}
