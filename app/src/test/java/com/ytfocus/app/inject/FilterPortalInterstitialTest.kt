package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * A captive portal (or any proxy interstitial) answers 200 with an HTML page. That body is not a filter list: the publisher
 * never wrote it, the signature check has nothing to say about it, and reporting it as REJECTED put a "filter list problem"
 * row on Home for a network the user could fix by signing in to the Wi-Fi - the app accused the list of a fault that was the
 * network's. It must end as OFFLINE, which the UI already treats as normal.
 *
 * A body that IS a JSON object and fails the signature stays REJECTED: that is either a bad publish or someone rewriting the
 * answer, and the user should hear about it.
 */
class FilterPortalInterstitialTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun sig(t: String) = "sig:" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sig(t) }
    private val now = 1_800_000_000_000L
    private val portal = "<html><head><title>Sign in</title></head><body>Log in to Wi-Fi to continue</body></html>"

    private class Fixed(private val byUrl: Map<String, FilterFetcher.R>) : FilterFetcher {
        val asked = ArrayList<String>()
        override fun get(url: String, etag: String?): FilterFetcher.R { asked += url; return byUrl[url] ?: FilterFetcher.R.Fail }
    }
    private class R(val out: FilterUpdater.Outcome, val got: FilterList?, val store: FilterStore, val asked: List<String>)

    private fun run(urls: Map<String, FilterFetcher.R>, extra: List<String> = emptyList()): R {
        val s = FilterStore(tmp.newFolder(), verify)
        s.save(ver(17), "\"e17\"", sig(ver(17)))
        val f = Fixed(urls)
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, f, now, true, urls.keys.toList(), extraUrls = { extra }) { got = it }
        return R(out, got, s, f.asked)
    }

    @Test fun aCaptivePortalPageOnEveryMirrorIsOfflineNotARejectedList() {
        val r = run(mapOf("mirror" to FilterFetcher.R.Ok(portal, null, null), "mirror2" to FilterFetcher.R.Ok(portal, null, null)))
        assertEquals("the network answered, the publisher did not", FilterUpdater.Outcome.OFFLINE, r.out)
        assertNull(r.got)
        assertEquals("the cached list is untouched", 17, r.store.loadList()?.version)
        assertEquals("both mirrors were asked before giving up", listOf("mirror", "mirror2"), r.asked)
    }

    @Test fun aPortalPageDoesNotHideANewerListOnTheNextSource() {
        val t = ver(18)
        val r = run(mapOf("mirror" to FilterFetcher.R.Ok(portal, null, null), "pinned" to FilterFetcher.R.Ok(t, null, sig(t))), extra = listOf("pinned"))
        assertEquals("a portal page is not newer, so the pinned copy is still asked", FilterUpdater.Outcome.UPDATED, r.out)
        assertEquals(18, r.got?.version)
        assertEquals(listOf("mirror", "pinned"), r.asked)
    }

    @Test fun anEmptyOrGarbageBodyIsAlsoTheNetworkNotTheList() {
        for (b in listOf("", "   \n", "<!doctype html><p>x", "upstream connect error")) {
            val r = run(mapOf("mirror" to FilterFetcher.R.Ok(b, null, null)))
            assertEquals("body ${b.take(12).ifEmpty { "(empty)" }}", FilterUpdater.Outcome.OFFLINE, r.out)
            assertNull(r.got)
        }
    }

    @Test fun aJsonBodyWithABadSignatureIsStillARejectedList() {
        /* the signature rule does not move: a JSON answer that is not signed by the maintainer key is a list problem */
        val t = ver(18)
        val r = run(mapOf("mirror" to FilterFetcher.R.Ok(t, null, "sig:forged")))
        assertEquals(FilterUpdater.Outcome.REJECTED, r.out)
        assertNull(r.got)
        assertEquals(17, r.store.loadList()?.version)
    }

    @Test fun aPortalPageIsNotASuccessfulRefresh() {
        val r = run(mapOf("mirror" to FilterFetcher.R.Ok(portal, null, null)))
        assertFalse(FilterUpdater.recordsSuccess(r.out))
    }
}
