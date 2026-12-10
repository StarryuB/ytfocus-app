package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Attack surface of revoke[] (the floor escape hatch): a list that revokes its own version is refused, a same-version
 *  body that names the cache in revoke[] is not re-applied, and the runaway-recovery escape (a lower signed list revoking
 *  a runaway cached version) still applies. */
class FilterRevokeAttackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun list(v: Int, revoke: Any) = org.json.JSONObject(base).put("version", v).put("revoke", revoke).toString()
    private fun raw(v: Int, revokeJson: String) = org.json.JSONObject(base).put("version", v).toString().replaceFirst("{", "{\"revoke\":$revokeJson,")
    private fun sigOf(t: String) = "sig-" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sigOf(t) }
    private class Fixed(val r: FilterFetcher.R) : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R = r }
    private val t0 = 1_800_000_000_000L
    private fun cache(v: Int): FilterStore { val s = FilterStore(tmp.newFolder(), verify); val t = list(v, org.json.JSONArray()); s.save(t, null, sigOf(t)); return s }
    private fun run(s: FilterStore, cur: Int, body: String): Pair<FilterUpdater.Outcome, FilterList?> {
        var got: FilterList? = null
        val o = FilterUpdater.update(FilterList.parse(list(cur, org.json.JSONArray()))!!, s, Fixed(FilterFetcher.R.Ok(body, null, sigOf(body))), t0, true, listOf("u")) { got = it }
        return o to got
    }

    @Test fun aListThatRevokesItsOwnVersionIsRefused() { assertNull(FilterList.parse(list(14, org.json.JSONArray(listOf(14))))) }
    @Test fun sameVersionRevokeIsNotReappliedOverTheCache() {
        val s = cache(14); val body = list(14, org.json.JSONArray(listOf(13)).put(14))
        val (_, got) = run(s, 14, body)
        assertNull("same version as the cache is not a rollback", got)
    }
    @Test fun aLowerListThatRevokesARunawayCachedVersionStillApplies() {
        /* the escape hatch the self-revoke refusal must not close: a runaway cached 1,000,000, a signed 15 that revokes it */
        val s = cache(1_000_000)
        val (o, got) = run(s, 1_000_000, list(15, org.json.JSONArray(listOf(1_000_000))))
        assertEquals(FilterUpdater.Outcome.UPDATED, o)
        assertEquals(15, got!!.version)
    }
    @Test fun replayedListNamingOtherVersionsDoesNothing() {
        val s = cache(40); val (o, got) = run(s, 40, list(30, org.json.JSONArray(listOf(29, 31, 39))))
        assertNull(got); assertEquals(FilterUpdater.Outcome.UNCHANGED, o); assertEquals(40, s.loadList()!!.version)
    }
    @Test fun revokeOfMoreThanFiftyIsRefused() { assertNull(FilterList.parse(list(15, org.json.JSONArray((1..51).toList())))); assertNotNull(FilterList.parse(list(60, org.json.JSONArray((1..50).toList())))) }
    @Test fun badRevokeEntriesRefuseTheWholeList() {
        for (bad in listOf("[-1]", "[0]", "[\"14\"]", "[1.5]", "[1000001]", "[null]", "[true]", "[[14]]", "\"14\"", "14", "{\"a\":1}", "[NaN]", "[1e2]"))
            assertNull("revoke $bad", FilterList.parse(raw(15, bad)))
    }
    @Test fun duplicateRevokeEntriesAreHarmless() { assertNotNull(FilterList.parse(list(20, org.json.JSONArray(listOf(14, 14, 14))))) }
    @Test fun hugeRevokeArrayWithinTheByteCapParsesFast() {
        val big = (1..100_000).joinToString(",", "[", "]")
        val t0n = System.nanoTime(); assertNull(FilterList.parse(raw(15, big))); val ms = (System.nanoTime() - t0n) / 1_000_000; assertTrue("under 2 s: $ms ms", ms < com.ytfocus.app.Slow.ms(2_000))
    }
}
