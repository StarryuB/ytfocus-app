package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The ledger the proxy feeds and Home reads, and the two selector-health questions that ride on it. Everything here is pure
 *  (the clock is a parameter), so each rule is asserted on the value it returns. */
class InjectEvidenceLedgerTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val t = InjectEvidence.tracker

    @Before fun clear() { t.reset() }

    @Test fun selStaleIsTrueOnlyWhenASelectorDied() {
        assertFalse("a page with nothing dead is not stale", InjectEvidence.selStale(InjectEvidence.Snapshot(pages = 1, lastPageAt = 0L, connects = 0, warn = false)))
        assertTrue("one dead selector is the whole signal", InjectEvidence.selStale(InjectEvidence.Snapshot(pages = 1, lastPageAt = 0L, connects = 0, warn = false, selDead = 1)))
    }

    @Test fun aGroupAtZeroIsDriftOnlyInsideTheTtlAndOnlyForKnownGroups() {
        val now = 1_000_000L
        t.healthReported("containers", primary = 0, chosen = 12, now = now)
        assertEquals("a known group at 0 is drift", listOf("containers"), t.healthDrift(now).map { it.group })
        assertTrue("the same report after the TTL is old news", t.healthDrift(now + InjectEvidence.HEALTH_TTL_MS).isEmpty())
        t.healthReported("not-a-group", primary = 0, chosen = 0, now = now)
        assertEquals("a foreign group cannot fill the ledger", 1, t.healthDrift(now).size)
        t.healthReported("title", primary = 4, chosen = 0, now = now)
        assertEquals("a group that still matches is not drift", 1, t.healthDrift(now).size)
    }

    @Test fun anAuditIsFreshOnlyInsideItsTtl() {
        val now = 2_000_000L
        assertFalse("no audit has arrived yet", t.selFresh(now))
        t.selectorAudit(dead = 7, total = 20, now = now)
        assertTrue(t.selFresh(now))
        assertTrue("one millisecond before the TTL it is still fresh", t.selFresh(now + InjectEvidence.SEL_AUDIT_TTL_MS - 1))
        assertFalse("a stale audit is not evidence about the page in front of the user", t.selFresh(now + InjectEvidence.SEL_AUDIT_TTL_MS))
        assertEquals("a fresh audit's dead count reaches the snapshot", 7, t.snapshot(now).selDead)
        assertEquals("a stale audit's counts are dropped", 0, t.snapshot(now + InjectEvidence.SEL_AUDIT_TTL_MS).selDead)
    }

    @Test fun aSampleNameIsGroupAndHashAndNohashWhenThePageSentNone() {
        fun r(group: String, hash: String) = SelectorHealth.Report(group = group, primary = 0, chosen = 3, delta = -2, page = "search", hash = hash, sampleBytes = 900)
        assertEquals("containers-1a2b3c4d.html", SelectorHealth.sampleName(r("containers", "1a2b3c4d")))
        assertEquals("the same page twice is one file", SelectorHealth.sampleName(r("containers", "1a2b3c4d")), SelectorHealth.sampleName(r("containers", "1a2b3c4d")))
        assertEquals("a page with no hash still gets a name", "containers-nohash.html", SelectorHealth.sampleName(r("containers", "")))
    }

    @Test fun staleNowCountsOnlyLivePageTypes() {
        val audit = SelectorHealth.FilterListAudit
        audit.reset()
        val now = 5_000_000L
        audit.report("search", total = 20, mask = ByteArray(3) { 0xFF.toByte() }, now = now)   /* 20 of 20 matched */
        assertEquals("nothing has died yet", 0, audit.staleNow(now))
        audit.report("search", total = 20, mask = ByteArray(3), now = now + 1_000)              /* none match now */
        assertEquals("all 20 stopped matching", 20, audit.staleNow(now + 2_000))
        assertEquals("after the TTL the count is not evidence any more", 0, audit.staleNow(now + 1_000 + InjectEvidence.SEL_AUDIT_TTL_MS))
        audit.reset()
    }
}
