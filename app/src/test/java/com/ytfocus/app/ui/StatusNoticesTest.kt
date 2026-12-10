package com.ytfocus.app.ui

import com.ytfocus.app.proxy.CaNote
import com.ytfocus.app.vpn.BackgroundLimits
import org.junit.Assert.*
import org.junit.Test

/** The three plain-fact lines (pages shown without filtering, secure DNS blocked, filtering skipped) are tier 3: listed on Status after PAGES_FILTERED, never a row or a count on Home. NOT COMPILED, NOT RUN. */
class StatusNoticesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val facts = listOf(HomeNotice.PAGES_FILTERED, HomeNotice.PAGE_SKIPPED, HomeNotice.DOH_BLOCKED, HomeNotice.JSON_SKIPPED)
    private fun set(n: List<HomeNotice>, ca: CaNote = CaNote.NONE) = attentionSet(ca, false, n, BackgroundLimits.Note.NONE)

    @Test fun statusListsThemInOrder() {
        assertEquals(listOf(Attn.PAGES_FILTERED, Attn.PAGE_SKIPPED, Attn.DOH_BLOCKED, Attn.JSON_SKIPPED), statusAttention(set(facts)))
    }
    @Test fun eachIsTierThree() {
        for (a in listOf(Attn.PAGE_SKIPPED, Attn.DOH_BLOCKED, Attn.JSON_SKIPPED)) assertEquals("$a", 3, a.tier)
    }
    @Test fun homeNeverShowsOrCountsThem() {
        assertEquals(AttentionPick(emptyList(), 0), pickAttention(set(facts)))
        assertEquals(AttentionPick(listOf(Attn.CERT_MISSING), 0), pickAttention(set(facts, CaNote.MISSING)))
    }
    @Test fun eachNoticeMapsAlone() {
        assertEquals(setOf(Attn.PAGE_SKIPPED), set(listOf(HomeNotice.PAGE_SKIPPED)))
        assertEquals(setOf(Attn.DOH_BLOCKED), set(listOf(HomeNotice.DOH_BLOCKED)))
        assertEquals(setOf(Attn.JSON_SKIPPED), set(listOf(HomeNotice.JSON_SKIPPED)))
    }
}
