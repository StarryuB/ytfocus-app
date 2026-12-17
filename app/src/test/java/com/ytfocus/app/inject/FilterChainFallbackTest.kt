package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * One mirror's answer must not end the chain before the next mirror and the commit-pinned URL have been asked.
 *
 * jsDelivr `@main` is cached per PoP and can serve a file from before the last push (FilterSources says why the pinned URL
 * exists), and raw.githubusercontent.com can be the one that is down. A signed list that is not newer than ours, or one this
 * version cannot parse, used to return straight out of the URL loop, so the pinned copy - the only one that cannot be
 * mixed-age - was never asked and a list that was there waited the whole 24 h.
 */
class FilterChainFallbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun sig(t: String) = "sig:" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sig(t) }
    private fun ok(t: String) = FilterFetcher.R.Ok(t, null, sig(t))

    private class Fixed(private val byUrl: Map<String, FilterFetcher.R>) : FilterFetcher {
        val asked = ArrayList<String>()
        override fun get(url: String, etag: String?): FilterFetcher.R { asked += url; return byUrl[url] ?: FilterFetcher.R.Fail }
    }

    private fun seed(v: Int): FilterStore = FilterStore(tmp.newFolder(), verify).also { s -> s.save(ver(v), null, sig(ver(v))) }

    @Test fun aMirrorServingAnOlderListDoesNotStopTheChain() {
        val s = seed(17)
        val f = Fixed(mapOf("m1" to ok(ver(3)), "m2" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true, listOf("m1", "m2")) { got = it }
        assertEquals("the second mirror holds the newer list", FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertEquals("the newer list is cached", 18, s.loadList()?.version)
        assertEquals(listOf("m1", "m2"), f.asked)
    }

    @Test fun aMirrorServingOurOwnVersionDoesNotStopTheChain() {
        val s = seed(17)
        val f = Fixed(mapOf("m1" to ok(ver(17)), "m2" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true, listOf("m1", "m2")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertEquals(listOf("m1", "m2"), f.asked)
    }

    @Test fun aValidListFromTheMirrorsDoesNotAskThePinnedCopy() {
        /* the pinned copy is the same commit main holds: when both mirrors answered a valid list, asking it spends a GitHub API call
           and two fetches to learn what the mirrors just said (this is one app open in the real "publisher is behind" state) */
        val s = seed(17)
        val f = Fixed(mapOf("m1" to ok(ver(3)), "m2" to ok(ver(3)), "pinned" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true,
            listOf("m1", "m2"), extraUrls = { listOf("pinned") }) { got = it }
        assertNotEquals(FilterUpdater.Outcome.UPDATED, out)
        assertNull(got)
        assertEquals("no request may reach the pinned copy", listOf("m1", "m2"), f.asked)
    }

    @Test fun aFailedMirrorStillAsksThePinnedCopy() {
        /* the case the pinned fallback exists for: one mirror is down, so only the commit-pinned copy can say what main holds */
        val s = seed(17)
        val f = Fixed(mapOf("m2" to ok(ver(3)), "pinned" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true,
            listOf("m1", "m2"), extraUrls = { listOf("pinned") }) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertEquals(listOf("m1", "m2", "pinned"), f.asked)
    }

    @Test fun aRejectedMirrorStillAsksThePinnedCopy() {
        val s = seed(17)
        val f = Fixed(mapOf("m1" to FilterFetcher.R.Ok(ver(18), null, "sig:forged"), "m2" to ok(ver(3)), "pinned" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true,
            listOf("m1", "m2"), extraUrls = { listOf("pinned") }) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertEquals(listOf("m1", "m2", "pinned"), f.asked)
    }

    @Test fun aSignedListThisVersionCannotParseDoesNotStopTheChain() {
        /* signed by the maintainer key, so it is not an attack: it is a list for a newer app (no css, no selectors), and the next mirror has one this version can use */
        val s = seed(17)
        val f = Fixed(mapOf("m1" to ok("{\"schema\":1,\"version\":99}"), "m2" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true, listOf("m1", "m2")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
        assertEquals(listOf("m1", "m2"), f.asked)
    }

    @Test fun anUnverifiedBodyStillStopsThatMirrorOnly() {
        /* the signature rule does not change: an unverified body is never parsed, and the next mirror is asked */
        val s = seed(17)
        val f = Fixed(mapOf("m1" to FilterFetcher.R.Ok(ver(18), null, "sig:forged"), "m2" to ok(ver(18))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true, listOf("m1", "m2")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(18, got?.version)
    }

    @Test fun nothingNewerAnywhereAppliesNothingAndKeepsTheCache() {
        val s = seed(17)
        val f = Fixed(mapOf("mirror" to ok(ver(3)), "pinned" to ok(ver(3))))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, 1_000_000L, true,
            listOf("mirror"), extraUrls = { listOf("pinned") }) { got = it }
        assertNotEquals("an older list is never an update", FilterUpdater.Outcome.UPDATED, out)
        assertNull("nothing is applied", got)
        assertEquals("the cached list stays", 17, s.loadList()?.version)
        assertEquals("the mirrors were asked; the pinned copy is not, because they answered", listOf("mirror"), f.asked)
    }
}
