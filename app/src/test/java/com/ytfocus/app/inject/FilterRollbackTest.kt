package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Version floor and rollback. The floor is the highest version ever accepted, so a bad signed list cannot be undone by a LOWER version (by design: it also stops replays).
 * The way back is a higher version. The one hole: a bad list with a version at the top of the allowed range (1,000,000) leaves no higher version. A signed list that
 * revokes the cached version must therefore be accepted even when its own version is lower. RED first, NOT run (no JVM on the rig).
 */
class FilterRollbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun list(v: Int, revoke: List<Int> = emptyList(), disabled: Boolean = false) =
        org.json.JSONObject(base).put("version", v).put("disabled", disabled).put("revoke", org.json.JSONArray(revoke)).toString()
    private fun sigOf(t: String) = "sig-" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sigOf(t) }
    private class Fixed(val r: FilterFetcher.R) : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R = r }
    private val t0 = 1_800_000_000_000L
    private fun cache(v: Int, disabled: Boolean = false): FilterStore { val s = FilterStore(tmp.newFolder(), verify); val t = list(v, disabled = disabled); s.save(t, null, sigOf(t)); return s }
    private fun run(s: FilterStore, cur: FilterList, body: String): Pair<FilterUpdater.Outcome, FilterList?> {
        var got: FilterList? = null
        val o = FilterUpdater.update(cur, s, Fixed(FilterFetcher.R.Ok(body, null, sigOf(body))), t0, true, listOf("u")) { got = it }
        return o to got
    }

    @Test fun aHigherVersionFixesABadList() {
        val s = cache(14); val bad = FilterList.parse(list(14))!!
        val (o, got) = run(s, bad, list(15))
        assertEquals(FilterUpdater.Outcome.UPDATED, o); assertEquals(15, got!!.version)
    }
    @Test fun aLowerVersionIsStillRefused() {
        val s = cache(14); val (o, got) = run(s, FilterList.parse(list(14))!!, list(13))
        assertNull(got); assertEquals(FilterUpdater.Outcome.UNCHANGED, o); assertEquals(14, s.loadList()!!.version)
    }
    @Test fun killSwitchRaisesTheFloorAndIsNotApplied() {
        val bundled = FilterList.parse(list(13))!!
        val s = cache(14); val (o, got) = run(s, FilterList.parse(list(14))!!, list(15, disabled = true))
        assertEquals(FilterUpdater.Outcome.UPDATED, o); assertTrue(got!!.disabled)
        assertSame(bundled.version, FilterList.effective(bundled, got).version)
    }
    @Test fun aListThatRevokesTheCachedVersionIsAcceptedEvenWhenLower() {
        val s = cache(1_000_000); val runaway = FilterList.parse(list(1_000_000))!!
        val (o, got) = run(s, runaway, list(15, revoke = listOf(1_000_000)))
        assertEquals(FilterUpdater.Outcome.UPDATED, o); assertEquals(15, got!!.version)
        assertEquals(15, s.loadList()!!.version)
    }
    @Test fun aReplayedListThatRevokesSomethingElseStaysRefused() {
        val s = cache(40); val (o, got) = run(s, FilterList.parse(list(40))!!, list(30, revoke = listOf(29)))
        assertNull(got); assertEquals(FilterUpdater.Outcome.UNCHANGED, o); assertEquals(40, s.loadList()!!.version)
    }
    @Test fun theRevokedBadListIsNotKeptAsPrev() {
        val s = cache(1_000_000); run(s, FilterList.parse(list(1_000_000))!!, list(15, revoke = listOf(1_000_000)))
        assertTrue(s.loadList()!!.version == 15)
    }
}
