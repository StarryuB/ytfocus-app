package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * Deterministic model (no threads, seeded) of the receive window of one bridge flow: the client sends only into the window it last heard,
 * segments and ACKs are delayed in order, the upstream writer drains chunks and may owe the client a "window reopened" ACK (TcpBridge.took).
 * Invariants: the client never sends past the advertised window, and once everything is drained the client has been told a usable window.
 * The OLD variant reads the window before and after the drain in two separate steps (what took() did); it is kept here to show the model catches the stall.
 * Theory from a model of the code, not a rig measurement. NOT COMPILED, NOT RUN by the author.
 */
class WindowReopenModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val MSS = 1400

    private class Sim(val atomicTook: Boolean, val sliver: Boolean, val rnd: java.util.Random, val mss: Int) {
        var queued = 0; var rcvd = 0L
        var sent = 0L; var acked = 0L; var lastWin = 65535
        val net = ArrayDeque<Int>(); val chunks = ArrayDeque<Int>(); val acks = ArrayDeque<Pair<Long, Int>>()
        var tookBefore = -1; var tookChunk = 0
        var violations = 0
        fun adv() = (65535 - queued).coerceIn(0, 65535)
        fun emit() { acks.addLast(Pair(rcvd, adv())) }   /* the window is read when the ACK is built, under the output lock in the code */
        fun need() = if (sliver) 1 else mss
        fun clientStep() {
            val room = lastWin.toLong() - (sent - acked)
            if (room >= need()) { val k = minOf(mss.toLong(), room).toInt(); sent += k; net.addLast(k) }
        }
        fun arriveStep() {
            val k = net.removeFirstOrNull() ?: return
            if (queued + k > 65535) { violations++; emit(); return }
            queued += k; rcvd += k; chunks.addLast(k); emit()
        }
        fun deliverStep() { val a = acks.removeFirstOrNull() ?: return; acked = a.first; lastWin = a.second }
        fun drainStep() {
            if (atomicTook) {
                val c = chunks.removeFirstOrNull() ?: return
                queued -= c
                if (TcpUtil.reopensWindow(queued, c, 2 * mss)) emit()
            } else if (tookBefore < 0) {
                val c = chunks.removeFirstOrNull() ?: return
                tookChunk = c; tookBefore = adv()
            } else {
                queued -= tookChunk
                val b = tookBefore; tookBefore = -1
                if (b < 2 * mss && adv() >= 2 * mss) emit()
            }
        }
        fun busy() = net.isNotEmpty() || chunks.isNotEmpty() || acks.isNotEmpty() || tookBefore >= 0
        fun settle() { var guard = 0; while (busy() && guard++ < 1_000_000) { arriveStep(); drainStep(); deliverStep() } }
        fun randomStep() {
            when (rnd.nextInt(11)) {
                0, 1, 2 -> clientStep()
                3, 4, 5 -> arriveStep()
                6, 7 -> drainStep()
                else -> deliverStep()
            }
        }
        fun stuck() = lastWin.toLong() - (sent - acked) < need()
    }

    @Test fun reopensWindowOnlyWhenTheWindowCrossesTwoSegmentsUpward() {
        assertTrue("window 0 -> 2800 crosses", TcpUtil.reopensWindow(62735, 2800, 2800))
        assertTrue("window 1400 -> 4200 crosses", TcpUtil.reopensWindow(61335, 2800, 2800))
        assertFalse("already open before the drain", TcpUtil.reopensWindow(10000, 1400, 2800))
        assertFalse("still shut after the drain", TcpUtil.reopensWindow(65000, 100, 2800))
        assertFalse("window 1400 -> 2799 does not cross", TcpUtil.reopensWindow(62736, 1399, 2800))
    }

    /** The advertised cap is not always 65535: upWindow() gives 32768 at a 128 MiB heap and 24576 at 96 MiB. The old
        rule compared against the constant, so on a small heap a full window never "reopened" and the client kept window 0
        with nothing in flight. Measured on the JVM at a 96 MiB heap: the client stopped at 25,160 of 8 MiB. */
    @Test fun theWindowReopensWhenTheAdvertisedCapIsSmallerThanSixtyFiveK() {
        assertFalse("a full 24576 window has not reopened", TcpUtil.reopensWindow(24576, 0, 24576, 2800))
        assertTrue("a full 24576 window that drains reopens", TcpUtil.reopensWindow(0, 24576, 24576, 2800))
        assertTrue("the crossing fires on a small window too", TcpUtil.reopensWindow(21776, 2800, 24576, 2800))
        assertFalse("the constant-65535 rule never fires on a 24576 window, which was the bug", TcpUtil.reopensWindow(0, 24576, 2800))
    }

    @Test fun theNewTookNeverStallsAndNeverOverrunsTheWindow() {
        for (sliver in listOf(true, false)) for (seed in 0 until 3000) {
            val s = Sim(true, sliver, java.util.Random(seed.toLong()), MSS)
            repeat(400) { s.randomStep() }
            s.settle()
            assertEquals("seed $seed sliver=$sliver: the client sent past the window it was given", 0, s.violations)
            assertEquals("seed $seed: everything drained", 0, s.queued)
            assertFalse("seed $seed sliver=$sliver: client holds window ${s.lastWin} with nothing in flight and the queue empty (stall)", s.stuck())
        }
    }

    /** The two-step read: before = 5000, three arrivals shut the window, then the drain sees "before >= 2 segments" and sends no reopen ACK. */
    @Test fun theOldTwoStepReadStallsOnThisInterleaving() {
        val s = Sim(false, true, java.util.Random(1), MSS)
        s.queued = 60535; s.chunks.addLast(3000); s.chunks.addLast(57535)
        s.drainStep()                                   /* reads before = 5000, takes the 3000 chunk */
        for (k in listOf(1400, 1400, 1400, 800)) s.net.addLast(k)
        s.sent = 5000; s.acked = 0
        repeat(4) { s.arriveStep() }                    /* window shut: queued 65535 */
        while (s.acks.isNotEmpty()) s.deliverStep()
        assertEquals(0, s.lastWin)
        s.settle()
        assertTrue("old reading: the client keeps window ${s.lastWin} after the queue is empty", s.stuck())
    }
}
