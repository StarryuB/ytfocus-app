package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Test

/** coverage-next-4 (inject part): FilterList.splitTop (private -> internal, visibility only) and
    FilterSources.pinnedUrls with a fake fetcher. */
class Next4InjectGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* ---- splitTop (inject/FilterList.kt) ---- */

    @Test fun splitTop_commasAtDepthZeroSplit() {
        assertEquals(listOf("a", "b", "c"), FilterList.splitTop("a,b,c"))
        assertEquals(listOf("single"), FilterList.splitTop("single"))
        assertEquals(listOf("a", ""), FilterList.splitTop("a,"))
    }

    @Test fun splitTop_parensAndBracketsProtect() {
        assertEquals(listOf(":is(a, b)", "c"), FilterList.splitTop(":is(a, b),c"))
        assertEquals(listOf("f(g(h,i),j)", "k"), FilterList.splitTop("f(g(h,i),j),k"))
        assertEquals(listOf("[x='a,b']", "c"), FilterList.splitTop("[x='a,b'],c"))
    }

    @Test fun splitTop_quotesAndEscapedQuotesProtect() {
        assertEquals(listOf("\"a,b\"", "c"), FilterList.splitTop("\"a,b\",c"))
        assertEquals(listOf("a'\\',b"), FilterList.splitTop("a'\\',b")) // an escaped quote does not end the string
        assertEquals(listOf("a'b,c"), FilterList.splitTop("a'b,c")) // a quote left open runs to the end of the string
    }

    /* ---- pinnedUrls (inject/FilterSources.kt) ---- */

    private fun fetcher(r: FilterFetcher.R): FilterFetcher = object : FilterFetcher {
        override fun get(url: String, etag: String?): FilterFetcher.R = r
    }

    @Test fun pinnedUrls_shaPinsOneUrlFailureGivesNone() {
        val sha = "a".repeat(40)
        val ok = fetcher(FilterFetcher.R.Ok(body = "{\"sha\":\"" + sha + "\"}", etag = null))
        assertEquals(listOf("https://cdn.jsdelivr.net/gh/StarryuB/ytfocus-filters@" + sha + "/filters.json"), FilterSources.pinnedUrls(ok))
        assertEquals(emptyList<String>(), FilterSources.pinnedUrls(fetcher(FilterFetcher.R.Fail)))
        assertEquals(emptyList<String>(), FilterSources.pinnedUrls(fetcher(FilterFetcher.R.Ok(body = "no sha here", etag = null))))
    }
}
