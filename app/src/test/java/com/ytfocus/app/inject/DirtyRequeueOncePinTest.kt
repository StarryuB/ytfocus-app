package com.ytfocus.app.inject

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * memory-longrun audit. RED (source pin, NOT RUN: no JVM). flushDirty carries the nodes it could not judge in one round
 * (cap 300) into the next round. On the audited base the carry-over block was pasted twice (a bad merge), so every round
 * re-queued the remainder twice: while a feed keeps mutating, the dirty[] array holds the same nodes several times over and
 * grows without a ceiling - page heap growing with runtime, exactly the class this audit hunts. The duplicate also carried a
 * leftover `while (a) { scanCard(a); ... }` after the loop, scanning the last card's ancestor chain once more per round.
 * Behavioral anchor: tools/mutation-storm-test.js (N=2000 storm) shows flushDirty never draining on the broken tree.
 * WANTED: exactly one carry-over per round, no sweep after the loop.
 */
class DirtyRequeueOncePinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val js = File("src/main/assets/injection.js").readText()

    @Test fun theOverflowIsRequeuedExactlyOncePerRound() {
        assertEquals(1, Regex("""dirty = list\.slice\(i\)\.concat\(dirty\)""").findAll(js).count())
    }

    @Test fun noAncestorSweepRunsAfterTheMarkLoop() {
        assertFalse(js.contains("while (a) { scanCard(a);"))
    }
}
