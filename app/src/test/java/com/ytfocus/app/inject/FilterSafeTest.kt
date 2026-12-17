package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Audit of FilterList.kt: torn cache writes, the 24 h gate after a rejected list, a clock in the future, generic selectors, the kill-switch fields, Reset filter list. */
class FilterSafeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun obj() = org.json.JSONObject(base)
    private fun onlySel(k: String, s: String) = obj().also { it.getJSONObject("selectors").put(k, org.json.JSONArray().put(s)) }.toString()
    /** A "signature" that is valid only for exactly this text, so a json/sig pair from two saves does not verify. */
    private fun sigOf(t: String) = "sig-" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sigOf(t) }
    private val day = FilterUpdater.INTERVAL_MS
    private val short = day - FilterUpdater.OFFLINE_RETRY_MS
    private val t0 = 1_800_000_000_000L

    private class Fixed(val r: FilterFetcher.R) : FilterFetcher { var calls = 0; override fun get(url: String, etag: String?): FilterFetcher.R { calls++; return r } }
    private val cur = FilterList(0, "", "{}", emptyList())

    /* ---- (1) atomic save, .prev fallback ---- */

    @Test fun saveLeavesNoTempFileAndKeepsThePreviousPairAsPrev() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        s.save(ver(20), "e1", sigOf(ver(20))); s.save(ver(21), "e2", sigOf(ver(21)))
        assertEquals(emptyList<String>(), d.list()!!.filter { it.endsWith(".tmp") })
        assertEquals(ver(20), File(d, "filters.json.prev").readText())
        assertEquals(sigOf(ver(20)), File(d, "filters.sig.prev").readText().trim())
        assertEquals(21, s.loadList()!!.version)
    }

    @Test fun aCrashBetweenTheJsonRenameAndTheSigRenameStillLoadsTheOldList() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        s.save(ver(20), null, sigOf(ver(20))); s.save(ver(21), null, sigOf(ver(21)))
        /* the state after "json renamed, sig not yet": new json, old signature */
        File(d, "filters.sig").writeText(sigOf(ver(20)))
        assertEquals("the pair does not verify: the .prev pair (20) must be used, not null", 20, s.loadList()?.version)
    }

    @Test fun aHandEditedMainJsonFallsBackToTheVerifiedPrev() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        s.save(ver(20), null, sigOf(ver(20))); s.save(ver(21), null, sigOf(ver(21)))
        File(d, "filters.json").writeText(ver(99))
        assertEquals(20, s.loadList()?.version)
    }

    @Test fun aPrevThatFailsVerificationIsNeverUsed() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        s.save(ver(20), null, sigOf(ver(20))); s.save(ver(21), null, sigOf(ver(21)))
        File(d, "filters.json").writeText("{corrupt"); File(d, "filters.json.prev").writeText(ver(50))
        assertNull(s.loadList())
    }

    /* ---- (2) REJECTED waits the short retry, not 24 h and not zero ---- */

    @Test fun aRejectedBodyIsRetriedAfterTheShortDelayNotEveryPageLoad() {
        /* two rejected bodies: a JSON object with no fields, and a good list with a bad signature (a body that is not JSON at all is OFFLINE) */
        for (r in listOf(FilterFetcher.R.Ok("{}", null, "x"), FilterFetcher.R.Ok(ver(30), null, "bad-signature"))) {
            val s = FilterStore(tmp.newFolder(), { t, sg -> sg == "x" })
            val f = Fixed(r)
            assertEquals(FilterUpdater.Outcome.REJECTED, FilterUpdater.update(cur, s, f, t0, false) {})
            assertEquals("the gate opens OFFLINE_RETRY_MS after the attempt", t0 - short, s.lastChecked())
            val n = f.calls
            assertEquals(FilterUpdater.Outcome.SKIPPED, FilterUpdater.update(cur, s, f, t0 + 30 * 60_000, false) {})
            assertEquals(n, f.calls)
            assertNotEquals(FilterUpdater.Outcome.SKIPPED, FilterUpdater.update(cur, s, f, t0 + FilterUpdater.OFFLINE_RETRY_MS + 1_000, false) {})
        }
    }

    /* ---- (3) a clock that was in the future ---- */

    @Test fun aFutureLastCheckedIsTreatedAsNeverChecked() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        File(d, "filters.checked").writeText((t0 + 400L * day).toString())
        val f = Fixed(FilterFetcher.R.Fail)
        assertEquals(FilterUpdater.Outcome.OFFLINE, FilterUpdater.update(cur, s, f, t0, false) {})
        assertTrue(f.calls > 0)
    }

    /* ---- (4) generic selectors ---- */

    @Test fun genericSelectorsAreRejectedInEveryGroup() {
        for (bad in listOf("body *", "html *", "div", "span", "a", "*", "body > *", "div, .ok-x", "html:not(.x)")) assertNull("'$bad'", FilterList.parse(onlySel("containers", bad)))
    }

    @Test fun specificSelectorsThatEndInATagStayValid() {
        for (ok in listOf("a[href*=\"/shorts/\"]", "ytm-item-section-renderer div.card", "ytm-rich-item-renderer:not([hidden])", "ytd-x:is(a, div)", "ytd-watch-metadata #channel-name a")) assertNotNull("'$ok'", FilterList.parse(onlySel("containers", ok)))
    }

    @Test fun aBareGenericTagRuleInTheCssIsRejectedToo() {
        val css = obj().getString("css")
        for (bad in listOf("div{display:none}", "a{display:none}", "span,.x{display:none}")) assertNull(bad, FilterList.parse(obj().put("css", "$css\n$bad").toString()))
    }

    /* ---- (6) disabled / revoke ---- */

    @Test fun disabledAndRevokeParseWithDefaults() {
        val a = FilterList.parse(base)!!
        assertFalse(a.disabled); assertEquals(emptyList<Int>(), a.revoke)
        val b = FilterList.parse(obj().put("disabled", true).put("revoke", org.json.JSONArray(listOf(3, 4))).toString())!!
        assertTrue(b.disabled); assertEquals(listOf(3, 4), b.revoke)
    }

    @Test fun disabledAndRevokeAreTypeChecked() {
        for ((k, v) in listOf<Pair<String, Any>>("disabled" to "yes", "disabled" to 1, "revoke" to "3", "revoke" to org.json.JSONArray(listOf("a")), "revoke" to org.json.JSONArray(listOf(-1)),
            "revoke" to org.json.JSONArray(listOf(1.5)), "revoke" to org.json.JSONArray((1..51).toList())))
            assertNull("$k=$v", FilterList.parse(obj().put(k, v).toString()))
    }

    @Test fun aDisabledListIsSavedButTheBundledOneIsApplied() {
        val bundled = FilterList.parse(ver(12))!!
        val off = FilterList.parse(obj().put("version", 40).put("disabled", true).toString())!!
        val on = FilterList.parse(ver(41))!!
        assertSame(bundled, FilterList.effective(bundled, off))
        assertSame(on, FilterList.effective(bundled, on))
        assertSame(bundled, FilterList.effective(bundled, null))
    }

    @Test fun savingAListThatRevokesTheOlderVersionDropsThePrevCopy() {
        val d = tmp.newFolder(); val s = FilterStore(d, verify)
        s.save(ver(20), null, sigOf(ver(20)))
        val t21 = obj().put("version", 21).put("revoke", org.json.JSONArray(listOf(20))).toString()
        s.save(t21, null, sigOf(t21))
        assertFalse(File(d, "filters.json.prev").exists())
        File(d, "filters.json").writeText("{corrupt")
        assertNull("a revoked version must not come back through .prev", s.loadList())
    }

    /* ---- Reset filter list ---- */

    @Test fun clearRemovesTheWholeCacheAndLaterLoadsSeeNothing() {
        val d = tmp.newFolder("filters"); val s = FilterStore(d, verify)
        s.save(ver(20), "e", sigOf(ver(20))); s.save(ver(21), "e", sigOf(ver(21))); s.markChecked(t0)
        s.clear()
        assertNull(s.loadList()); assertNull(s.etag()); assertEquals(0L, s.lastChecked())
        assertEquals(emptyList<String>(), d.list()?.toList() ?: emptyList<String>())
    }
}
