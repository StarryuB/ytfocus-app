package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

val ALLOW: (String, String?) -> Boolean = { _, _ -> true }

class FilterListTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()

    private val bundledText: String by lazy { File("../filters/filters.json").readText() }

    private fun withVersion(v: Int): String =
        bundledText.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")

    private class Fake(val results: List<FilterFetcher.R>) : FilterFetcher {
        var calls = 0; val etags = mutableListOf<String?>()
        override fun get(url: String, etag: String?): FilterFetcher.R { etags.add(etag); return results[minOf(calls++, results.size - 1)] }
    }

    @Test fun bundledListParses() {
        val l = FilterList.parse(bundledText)
        assertNotNull(l)
        assertTrue(l!!.version >= 1)
        assertTrue(l.css.contains("ytf-hide-home"))
        assertTrue(l.presets.map { it.id }.containsAll(listOf("code", "study", "games", "drama")))
        FilterList.REQUIRED.forEach { assertTrue(it, JSONObjectOf(l.selectorsJson).has(it)) }
    }
    private fun JSONObjectOf(s: String) = org.json.JSONObject(s)

    @Test fun rejectsBadInput() {
        assertNull(FilterList.parse(null))
        assertNull(FilterList.parse(""))
        assertNull(FilterList.parse("{not json"))
        assertNull(FilterList.parse("[]"))
        assertNull(FilterList.parse(bundledText.replace("\"schema\": 1", "\"schema\": 2")))
        assertNull(FilterList.parse(withVersion(0)))
        assertNull(FilterList.parse(bundledText.replace("\"containers\"", "\"containersX\"")))
        assertNull(FilterList.parse(bundledText.replaceFirst("\"css\":", "\"cssX\":")))
        assertNull(FilterList.parse("x".repeat(FilterList.MAX_BYTES + 1)))
    }

    @Test fun pickKeepsHigherVersionOnly() {
        val a = FilterList.parse(withVersion(5))!!; val b = FilterList.parse(withVersion(7))!!; val c = FilterList.parse(withVersion(5))!!
        assertSame(b, FilterList.pick(a, b))
        assertSame(a, FilterList.pick(a, c))
        assertSame(b, FilterList.pick(b, a))
        assertSame(a, FilterList.pick(a, null))
    }

    @Test fun storeRoundTripAndEtag() {
        val s = FilterStore(verify = ALLOW, dir = File(tmp.root, "f"))
        assertNull(s.loadList()); assertNull(s.etag())
        s.save(withVersion(3), "\"abc\"")
        assertEquals(3, s.loadList()!!.version); assertEquals("\"abc\"", s.etag())
        s.save(withVersion(4), null)
        assertEquals(4, s.loadList()!!.version); assertNull(s.etag())
    }

    @Test fun corruptCacheIsIgnored() {
        val dir = File(tmp.root, "g"); dir.mkdirs(); File(dir, "filters.json").writeText("{broken")
        assertNull(FilterStore(verify = ALLOW, dir = dir).loadList())
    }

    @Test fun updateAcceptsHigherVersion() {
        val cur = FilterList.parse(withVersion(1))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "u"))
        var got: FilterList? = null
        val out = FilterUpdater.update(cur, store, Fake(listOf(FilterList_ok(withVersion(2), "\"e2\""))), 1000L, true, listOf("u1")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(2, got!!.version); assertEquals(2, store.loadList()!!.version); assertEquals("\"e2\"", store.etag())
    }
    private fun FilterList_ok(b: String, e: String?) = FilterFetcher.R.Ok(b, e)

    @Test fun badBodyKeepsOldList() {
        val cur = FilterList.parse(withVersion(4))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "b")); store.save(withVersion(4), "\"e4\"")
        var called = false
        /* a JSON object with no schema/css/selectors is a list attempt that is wrong, so REJECTED (not JSON at all is OFFLINE: FilterBodyShapeTest) */
        val out = FilterUpdater.update(cur, store, Fake(listOf(FilterFetcher.R.Ok("{}", "\"bad\""))), 5L, true, listOf("u1")) { called = true }
        assertEquals(FilterUpdater.Outcome.REJECTED, out); assertFalse(called)
        assertEquals(4, store.loadList()!!.version); assertEquals("\"e4\"", store.etag())
    }

    @Test fun lowerOrEqualVersionIsNotApplied() {
        val cur = FilterList.parse(withVersion(6))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "l"))
        var called = false
        val o1 = FilterUpdater.update(cur, store, Fake(listOf(FilterList_ok(withVersion(5), null))), 1L, true, listOf("u")) { called = true }
        val o2 = FilterUpdater.update(cur, store, Fake(listOf(FilterList_ok(withVersion(6), null))), 2L, true, listOf("u")) { called = true }
        assertEquals("older than ours: the publisher is behind", FilterUpdater.Outcome.STALE, o1); assertEquals("exactly ours: nothing to do", FilterUpdater.Outcome.UNCHANGED, o2); assertFalse(called)
        assertNull(store.loadList())
    }

    @Test fun networkErrorFallsToSecondUrlThenOffline() {
        val cur = FilterList.parse(withVersion(1))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "n"))
        val f = Fake(listOf(FilterFetcher.R.Fail, FilterList_ok(withVersion(9), null)))
        assertEquals(FilterUpdater.Outcome.UPDATED, FilterUpdater.update(cur, store, f, 1L, true, listOf("a", "b")) {})
        val f2 = Fake(listOf(FilterFetcher.R.Fail))
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, FilterStore(verify = ALLOW, dir = File(tmp.root, "n2")), f2, 1L, true, listOf("a", "b")) {})
        assertEquals(2, f2.calls)
    }

    @Test fun notModifiedKeepsCacheAndSendsEtag() {
        val cur = FilterList.parse(withVersion(2))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "m")); store.save(withVersion(2), "\"e2\"")
        val f = Fake(listOf(FilterFetcher.R.NotModified))
        assertEquals(FilterUpdater.Outcome.UNCHANGED, FilterUpdater.update(cur, store, f, 1L, true, listOf("a")) {})
        assertEquals("\"e2\"", f.etags[0])
    }

    @Test fun dailySpacingIsRespectedUnlessForced() {
        val cur = FilterList.parse(withVersion(1))!!
        val store = FilterStore(verify = ALLOW, dir = File(tmp.root, "d"))
        store.markChecked(1_000_000L)
        val f = Fake(listOf(FilterFetcher.R.Fail))
        assertEquals(FilterUpdater.Outcome.SKIPPED, FilterUpdater.update(cur, store, f, 1_000_000L + 1000, false, listOf("a")) {})
        assertEquals(0, f.calls)
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, store, f, 1_000_000L + 1000, true, listOf("a")) {})
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, store, f, 1_000_000L + FilterUpdater.INTERVAL_MS + 1, false, listOf("a")) {})
    }

    @Test fun presetsFromListHaveKnownKeywordSyntax() {
        val l = FilterList.parse(bundledText)!!
        for (p in l.presets) for (k in p.keywords) assertTrue(k, JsonFilter.Kw(k).phrase.isNotEmpty())
    }
}

class BundledAssetsSyncTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /** Legacy tools still read assets/injection.css; it must stay identical to the css in filters.json (regenerate with tools/filters/build-css.js). */
    @Test fun injectionCssMatchesFiltersJson() {
        val l = FilterList.parse(File("../filters/filters.json").readText())!!
        assertEquals(File("src/main/assets/injection.css").readText(), l.css)
    }
}
