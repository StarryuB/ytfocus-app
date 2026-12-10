package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class FilterSourcesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private fun sign(text: String): String =
        Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").apply { initSign(kp.private); update(text.toByteArray()) }.sign())
    private val verify: (String, String?) -> Boolean = { t, s -> FilterVerifier.verify(t, s, kp.public) }
    private class Fake(val fn: (String) -> FilterFetcher.R) : FilterFetcher {
        val seen = mutableListOf<String>()
        override fun get(url: String, etag: String?): FilterFetcher.R { seen += url; return fn(url) }
    }

    private val sha = "0e786bc73bc4c51281bf72bd5cd83dde4be9c750"

    @Test fun pinnedUrlIsCommitPinned() =
        assertEquals("https://cdn.jsdelivr.net/gh/StarryuB/ytfocus-filters@$sha/filters.json", FilterSources.pinnedUrl(sha))

    @Test fun latestShaParsesApiBody() {
        val body = "{\"sha\":\"$sha\",\"node_id\":\"x\",\"commit\":{\"message\":\"m\"}}"
        assertEquals(sha, FilterSources.latestSha(Fake { FilterFetcher.R.Ok(body, null) }, "api"))
    }

    @Test fun latestShaNullOnFailureOrGarbage() {
        assertNull(FilterSources.latestSha(Fake { FilterFetcher.R.Fail }, "api"))
        assertNull(FilterSources.latestSha(Fake { FilterFetcher.R.Ok("{}", null) }, "api"))
    }

    @Test fun pinnedFallbackAppliesSignedListWhenMirrorsFail() {
        val cur = FilterList.parse(ver(2))!!
        val store = FilterStore(File(tmp.root, "b"), verify)
        val pin = FilterSources.pinnedUrl(sha)
        val f = Fake { u -> when (u) {
            "u1" -> FilterFetcher.R.Fail
            "u2" -> FilterFetcher.R.Ok(ver(3), "\"e\"", "badsig")
            pin -> FilterFetcher.R.Ok(ver(3), "\"e\"", sign(ver(3)))
            else -> FilterFetcher.R.Fail
        } }
        var got: FilterList? = null
        val out = FilterUpdater.update(cur, store, f, 1L, true, listOf("u1", "u2"), { listOf(pin) }) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertEquals(3, got!!.version)
        assertEquals(3, store.loadList()!!.version)
    }

    @Test fun extraUrlsNotConsultedOnNotModified() {
        val cur = FilterList.parse(ver(2))!!
        val store = FilterStore(File(tmp.root, "c"), verify)
        store.save(ver(2), "\"e\"", sign(ver(2)))   /* a 304 is "unchanged" only when If-None-Match was sent: the cache must hold this list and its ETag */
        var extraCalled = false
        val f = Fake { FilterFetcher.R.NotModified }
        val out = FilterUpdater.update(cur, store, f, 1L, true, listOf("u1"), { extraCalled = true; listOf("x") }) {}
        assertEquals(FilterUpdater.Outcome.UNCHANGED, out)
        assertFalse(extraCalled)
    }

    /** pin: a 304 with no cached list/ETag is a protocol error (not UNCHANGED), so the pinned fallback is tried. */
    @Test fun notModifiedWithoutAnEtagIsOfflineAndTheExtraUrlsAreTried() {
        val cur = FilterList.parse(ver(2))!!
        val store = FilterStore(File(tmp.root, "c2"), verify)
        var extraCalled = false
        val out = FilterUpdater.update(cur, store, Fake { FilterFetcher.R.NotModified }, 1L, true, listOf("u1"), { extraCalled = true; listOf("x") }) {}
        assertEquals(FilterUpdater.Outcome.OFFLINE, out)
        assertTrue(extraCalled)
    }

    @Test fun extraUrlsNotConsultedWhenMirrorUpdates() {
        val cur = FilterList.parse(ver(2))!!
        val store = FilterStore(File(tmp.root, "d"), verify)
        var extraCalled = false
        val f = Fake { FilterFetcher.R.Ok(ver(3), "\"e\"", sign(ver(3))) }
        val out = FilterUpdater.update(cur, store, f, 1L, true, listOf("u1"), { extraCalled = true; listOf("x") }) {}
        assertEquals(FilterUpdater.Outcome.UPDATED, out)
        assertFalse(extraCalled)
    }
}
