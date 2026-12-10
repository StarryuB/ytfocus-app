package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The kill switch ("disabled": true) raises the version floor: an older signed list replayed by a stale mirror must not replace it. */
class FilterFloorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun off(v: Int) = org.json.JSONObject(base).put("version", v).put("disabled", true).toString()
    private fun sigOf(t: String) = "sig-" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sigOf(t) }
    private class Fixed(val r: FilterFetcher.R) : FilterFetcher { override fun get(url: String, etag: String?): FilterFetcher.R = r }
    private val t0 = 1_800_000_000_000L

    @Test fun aReplayedOlderSignedListDoesNotReplaceTheKillSwitch() {
        val bundled = FilterList.parse(ver(12))!!
        val s = FilterStore(tmp.newFolder(), verify)
        s.save(off(40), null, sigOf(off(40)))
        var got: FilterList? = null
        val replay = ver(30)
        val out = FilterUpdater.update(bundled, s, Fixed(FilterFetcher.R.Ok(replay, null, sigOf(replay))), t0, true, listOf("u")) { got = it }
        assertNull("the v30 list must not be applied", got)
        assertEquals(FilterUpdater.Outcome.UNCHANGED, out)
        assertEquals("the cached kill switch must stay", 40, s.loadList()!!.version)
        assertTrue(s.loadList()!!.disabled)
    }

    @Test fun aNewerSignedListStillReplacesTheKillSwitch_regression() {
        val bundled = FilterList.parse(ver(12))!!
        val s = FilterStore(tmp.newFolder(), verify)
        s.save(off(40), null, sigOf(off(40)))
        var got: FilterList? = null
        val newer = ver(41)
        val out = FilterUpdater.update(bundled, s, Fixed(FilterFetcher.R.Ok(newer, null, sigOf(newer))), t0, true, listOf("u")) { got = it }
        assertEquals(FilterUpdater.Outcome.UPDATED, out); assertEquals(41, got!!.version)
        assertEquals(41, s.loadList()!!.version)
    }
}
