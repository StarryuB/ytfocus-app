package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Date

/* Phone clock wrong or jumping: leaf (backdated 1 day, 90 days long, never past the CA) and CA (backdated 1 day, 730 days) against an injected clock.
   Written, NOT run (no gradle on the rig). */
class CertsSkewTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val day = 24L * 3600 * 1000
    private val t = 1_800_000_000_000L

    private fun ca(at: Long): CaMaterial { val d = tmp.newFolder(); return generateCa(d, File(d, "k"), File(d, "c"), nowMs = at) }
    private fun assertServes(certs: Certs, m: CaMaterial, now: Long, why: String) {
        certs.serverContext("m.youtube.com")
        val leaf = certs.leafFor("m.youtube.com")!!
        leaf.verify(m.cert.publicKey)
        leaf.checkValidity(Date(now))   /* throws when the browser, with this clock, would call it expired or not yet valid */
        assertTrue(why, leaf.notAfter.time <= m.cert.notAfter.time)
    }

    @Test fun clockOneDayAheadOrBehindStillGetsAValidLeaf() {
        val m = ca(t)
        for (off in listOf(-day, day)) {
            var now = t + off
            val certs = Certs(m, clock = { now })
            assertServes(certs, m, now, "offset $off")
        }
    }

    @Test fun clockBackByLessThanTheBackdateKeepsTheCachedLeaf() {
        val m = ca(t - 10 * day)
        var now = t
        val certs = Certs(m, clock = { now })
        certs.serverContext("m.youtube.com")
        now = t - 12 * 3600 * 1000L
        certs.serverContext("m.youtube.com")
        assertEquals("still valid at the earlier clock: no new forge", 1, certs.forgedCount.get())
        assertServes(certs, m, now, "after a 12 h step back")
    }

    @Test fun clockJumpsBackAYearAfterTheLeafWasForged() {
        val m = ca(t - 10 * day)
        var now = t
        val certs = Certs(m, clock = { now })
        certs.serverContext("m.youtube.com")
        now = t - 365 * day
        assertServes(certs, m, now, "after a year back")
        assertEquals(2, certs.forgedCount.get())
    }

    @Test fun clockJumpsAheadAYearWhileTheCaIsStillValid() {
        val m = ca(t - 100 * day)   /* ends t + 630 d */
        var now = t
        val certs = Certs(m, clock = { now })
        certs.serverContext("m.youtube.com")
        now = t + 365 * day
        assertServes(certs, m, now, "a year ahead, CA still valid")
        assertEquals(2, certs.forgedCount.get())
    }

    @Test fun cachedLeafIsNotServedOnceTheClockPassesTheCaEnd() {
        val m = ca(t - 700 * day)   /* ends t + 30 d, so the cached leaf is capped at the CA end */
        var now = t
        val certs = Certs(m, clock = { now })
        certs.serverContext("m.youtube.com")
        assertEquals(m.cert.notAfter.time / 1000, certs.leafFor("m.youtube.com")!!.notAfter.time / 1000)
        now = t + 31 * day
        val r = runCatching { certs.serverContext("m.youtube.com") }
        assertTrue("an expired leaf was served from the cache", r.isFailure)
    }

    /* Accepted, pinned: a CA made while the clock was AHEAD starts in the future. Only the end date is checked (a clock that is behind must
       not throw the user's CA away), so it is kept; it cannot be told from a clock that is only temporarily behind. */
    @Test fun caMadeWithAClockAheadIsKeptWhenTheClockIsCorrected() {
        val m = ca(t + 400 * day)
        assertNotNull(parseCaAt(m.key.encoded, m.cert.encoded, t))
    }
}
