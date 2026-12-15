package com.ytfocus.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* The beacon the page script sends (POST /__ytf_diag?v=1&...). The channel is closed: only DiagParse.KEYS travel, every number is
   digits-only and clamped, and the keyword is the one free value. These tests are the contract the JS side is written against
   (tools/diag-beacon-test.js sends the same shapes). */
class DiagReportTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val now = 1_800_000_000_000L

    private fun parse(target: String, at: Long = now) = DiagParse.parse(target, at)

    @Test fun aBeaconParsesIntoCounters() {
        val r = parse("/__ytf_diag?v=1&pl=3&pg=search&hd=12&kw=9&tg=3&sw=40&st=240&sl=6&sx=14")!!
        assertEquals(DiagPage.SEARCH, r.page)
        assertEquals(3, r.pageLoad)
        assertEquals(12, r.hidden)
        assertEquals(9, r.hiddenKeyword)
        assertEquals(3, r.hiddenToggle)
        assertEquals(40, r.sweeps)
        assertEquals(240, r.sweepMs)
        assertEquals(6, r.lastMs)
        assertEquals(14, r.maxMs)
        assertNull(r.block)
        assertEquals(now, r.at)
    }

    @Test fun theKeywordThatBlockedTravelsWithItsPageAndTime() {
        val r = parse("/__ytf_diag?v=1&pl=1&pg=home&hd=4&kw=4&tg=0&sw=9&st=30&sl=3&sx=5&bk=lofi&bpg=search&bat=" + (now - 12_000))!!
        val b = r.block!!
        assertEquals("lofi", b.keyword)
        assertEquals(DiagPage.SEARCH, b.page)
        assertEquals(now - 12_000, b.at)
    }

    @Test fun aPercentEncodedKeywordIsDecoded() {
        val r = parse("/__ytf_diag?v=1&pg=home&bk=ch%E1%BB%ADi%20nhau&bpg=home&bat=" + now)!!
        assertEquals("chửi nhau", r.block!!.keyword)
    }

    @Test fun controlCharactersAndLongKeywordsAreCutShort() {
        val r = parse("/__ytf_diag?v=1&pg=home&bk=%00a%0Ab%09c&bpg=home&bat=" + now)!!
        assertEquals("a b c", r.block!!.keyword)
        val long = "x".repeat(200)
        val r2 = parse("/__ytf_diag?v=1&pg=home&bk=$long&bpg=home&bat=" + now)!!
        assertEquals(DiagParse.MAX_KEYWORD, r2.block!!.keyword.length)
    }

    /** The whole point of the closed key set: a payload cannot carry a title, a URL or a video id, so nothing downstream can log one. */
    @Test fun keysThatAreNotOursAreDropped() {
        val r = parse("/__ytf_diag?v=1&pg=search&hd=2&title=Secret%20Video&url=https%3A%2F%2Fyoutu.be%2FdQw4w9WgXcQ&id=dQw4w9WgXcQ&channel=SomeChannel")!!
        assertEquals(2, r.hidden)
        val log = DiagLog.text(DiagStats.Snapshot(pages = 1, hidden = 2), env(), now)
        for (bad in listOf("Secret", "youtu.be", "dQw4w9WgXcQ", "SomeChannel", "http")) assertTrue("log holds $bad:\n$log", !log.contains(bad))
        /* and the report itself has no free-text field: the keyword inside DiagBlock is the only String in the model */
        val freeText = DiagReport::class.java.declaredFields.filter { it.type == String::class.java }.map { it.name }
        assertEquals(emptyList<String>(), freeText)
    }

    @Test fun aTargetThatIsNotABeaconIsRefused() {
        assertNull(parse("/__ytf_diag"))
        assertNull(parse("/__ytf_diag?v=2&pg=search"))
        assertNull(parse("/__ytf_diag?pg=search"))
        assertNull(parse("/results?search_query=x"))
        assertNull(parse("/__ytf_diag?v=1&pg=" + "search".repeat(400)))
    }

    @Test fun numbersThatAreNotNumbersReadAsZeroAndNeverOverflow() {
        assertEquals(0, parse("/__ytf_diag?v=1&pg=search&hd=-5")!!.hidden)
        assertEquals(0, parse("/__ytf_diag?v=1&pg=search&hd=12a")!!.hidden)
        assertEquals(0, parse("/__ytf_diag?v=1&pg=search&hd=12345678901")!!.hidden)
        assertEquals(9_999_999, parse("/__ytf_diag?v=1&pg=search&hd=9999999")!!.hidden)
    }

    @Test fun aPageTypeNobodyKnowsIsOther() {
        assertEquals(DiagPage.OTHER, parse("/__ytf_diag?v=1&pg=<script>")!!.page)
        assertEquals(DiagPage.OTHER, parse("/__ytf_diag?v=1")!!.page)
        for (p in DiagPage.values()) assertEquals(p, DiagPage.of(p.token))
    }

    @Test fun aBlockOlderThanADayOrFromTheFutureIsNoBlock() {
        assertNull(parse("/__ytf_diag?v=1&pg=home&bk=lofi&bpg=home&bat=" + (now - DiagParse.MAX_BLOCK_AGE_MS - 1))!!.block)
        assertNull(parse("/__ytf_diag?v=1&pg=home&bk=lofi&bpg=home&bat=" + (now + 5 * 60_000))!!.block)
        assertNotNull(parse("/__ytf_diag?v=1&pg=home&bk=lofi&bpg=home&bat=" + (now - 1_000))!!.block)
        /* a keyword with no time is no block: the page cannot claim a block that never happened */
        assertNull(parse("/__ytf_diag?v=1&pg=home&bk=lofi&bpg=home")!!.block)
    }

    private fun env() = DiagLog.Env("1.48", 58, "en", 34, running = true)
}
