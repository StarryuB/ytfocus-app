package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

class ResetGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun resetBetweenSnapshotAndApplyDropsTheResult() {
        val g = ResetGuard()
        val s = g.snapshot()
        g.invalidate()
        var applied = false
        assertFalse(g.runIfValid(s) { applied = true })
        assertFalse(applied)
        assertFalse(g.stillValid(s))
    }

    @Test fun noResetAppliesOnce() {
        val g = ResetGuard()
        val s = g.snapshot()
        var n = 0
        assertTrue(g.runIfValid(s) { n++ })
        assertEquals(1, n)
        assertTrue(g.stillValid(s))
    }

    @Test fun snapshotAfterResetIsValid() {
        val g = ResetGuard()
        g.invalidate()
        val s = g.snapshot()
        assertTrue(g.runIfValid(s) {})
    }

    /** Seeded model: a result applies exactly when no reset happened since its snapshot. */
    @Test fun seededInterleavingsMatchModel() {
        for (seed in 1..200) {
            val r = java.util.Random(seed.toLong())
            val g = ResetGuard()
            var resets = 0
            val open = ArrayList<IntArray>()   /* [snapshot, resets at snapshot] */
            repeat(300) {
                when (r.nextInt(3)) {
                    0 -> open.add(intArrayOf(g.snapshot(), resets))
                    1 -> { g.invalidate(); resets++ }
                    else -> if (open.isNotEmpty()) {
                        val j = open.removeAt(r.nextInt(open.size))
                        var ran = false
                        val ok = g.runIfValid(j[0]) { ran = true }
                        assertEquals("seed $seed", j[1] == resets, ok)
                        assertEquals(ok, ran)
                    }
                }
            }
        }
    }

    /** An apply in progress finishes before a reset returns: invalidate never interleaves with the apply body. */
    @Test fun invalidateWaitsForApplyInProgress() {
        val g = ResetGuard()
        val s = g.snapshot()
        val inApply = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val log = java.util.Collections.synchronizedList(ArrayList<String>())
        val t = Thread { g.runIfValid(s) { inApply.countDown(); release.await(); log.add("apply") } }
        t.start()
        assertTrue(inApply.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS))
        val u = Thread { g.invalidate(); log.add("reset") }
        u.start()
        Thread.sleep(com.ytfocus.app.Slow.ms(100))   /* "has not run yet": a window, safe in the slow direction */
        assertEquals(emptyList<String>(), log.toList())
        release.countDown(); t.join(com.ytfocus.app.Slow.ms(5_000)); u.join(com.ytfocus.app.Slow.ms(5_000))
        assertEquals(listOf("apply", "reset"), log.toList())
    }
}
