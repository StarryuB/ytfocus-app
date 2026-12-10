package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.*
import org.junit.Test

/**
 * Seeded model of the wait loop in TcpBridge.sendData with a fake clock (ns). Each wake-up lasts 0..200 ms (an ACK or probe of the client
 * wakes it early); the client reopens its window after a random pause P in 0..400 s. The loop is the production one: wait, then
 * ZeroWindow.expired(start, now, limit), then a reset with a reason. NOT COMPILED, NOT RUN.
 */
class ZeroWindowModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val limitMs = 300_000L

    private class Result(val killedAtMs: Long?, val reason: String?, val wakes: Int)

    private fun run(seed: Long, pauseMs: Long, earlyWakes: Boolean): Result {
        val r = java.util.Random(seed)
        var now = 5_000_000_000L   /* any nanoTime origin */
        val start = now
        var wakes = 0
        var reason: String? = null
        while (true) {
            if (now - start >= pauseMs * 1_000_000) return Result(null, null, wakes)   /* window reopened: the segment goes */
            val waitMs = if (earlyWakes) r.nextInt(201) else 200
            now += waitMs * 1_000_000L; wakes++
            if (ZeroWindow.expired(start, now, limitMs)) { reason = "zero-window-limit"; return Result((now - start) / 1_000_000, reason, wakes) }
        }
    }

    @Test fun nothingIsKilledBefore300sByTheClockHoweverManyWakeUps() {
        for (seed in 1L..2000L) {
            val r = java.util.Random(seed)
            val p = r.nextInt(400_001).toLong()
            for (early in listOf(true, false)) {
                val res = run(seed, p, early)
                if (p <= limitMs) assertNull("seed $seed pause $p early=$early", res.killedAtMs)
                else {
                    val at = res.killedAtMs!!
                    assertTrue("seed $seed: killed after the limit, not before: $at", at > limitMs)
                    assertTrue("seed $seed: and within one wait of it: $at", at <= limitMs + 200)
                    assertEquals("a kill always carries a reason", "zero-window-limit", res.reason)
                }
            }
        }
    }

    @Test fun manyEarlyWakesDoNotShortenTheLimit() {
        /* the 1.38 bug: 151 wake-ups killed the flow. With every wake at 1 ms, 300 s needs 300000 wake-ups, never 151 */
        var now = 0L; val start = now; var wakes = 0
        while (!ZeroWindow.expired(start, now, limitMs)) { now += 1_000_000L; wakes++ }
        assertTrue(wakes > 299_000)
    }

    @Test fun boundaryIsStrict() {
        assertFalse(ZeroWindow.expired(0, 300_000L * 1_000_000, limitMs))
        assertTrue(ZeroWindow.expired(0, 300_001L * 1_000_000, limitMs))
    }

    /** Production wiring (whitespace stripped): the loop waits, then asks ZeroWindow, then resets with a reason; a reset closes the upstream socket and ends the loop. */
    @Test fun productionLoopUsesTheClockRuleAndResetsWithAReason() {
        val s = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")
        val w = s.indexOf("f.lock.wait(200)")
        assertTrue(w > 0)
        val after = SrcPin.between(s, "f.lock.wait(200)", "if(f.dead)returnfalse")
        assertTrue(after.contains("ZeroWindow.expired(stallStart,System.nanoTime(),zeroWindowKillMs.toLong())"))
        assertTrue(after.contains("sendFinAndRst(f,\"zero-window-limit\")"))
        assertFalse(s.contains("waited+=200"))
        val body = SrcPin.between(s, "privatefunsendFinAndRst(", "kill(f)}")   // up to the call that ends the function, so the pin also proves kill(f) follows sendRst(f) inside it
        assertTrue(body.contains("sendRst(f)") && !body.removePrefix("privatefunsendFinAndRst(").contains("privatefun"))
        val kb = SrcPin.between(s, "privatefunkill(f:Flow)", "privatefunsendRst(f:Flow)")
        assertTrue(kb.contains("f.dead=true") && kb.contains("f.up?.close()") && kb.contains("f.lock.notifyAll()"))
    }
}
