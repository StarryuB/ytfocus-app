package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. Worker threads of the TCP bridge are bounded by the flow table only while a flow is in it. kill() removes the flow at once, but its worker can still run
 * (a DNS-over-TCP flow finishes the resolve it is in: up to 3 s UDP + 3 s TCP, DnsUpstream totalMs 3000 twice), and a new SYN is admitted as soon as flows.size < MAX_FLOWS.
 * With Int.MAX_VALUE as the pool maximum, SYN-then-RST churn of r flows per second leaves about r x 6 extra worker threads (100 per second: 600) on top of ThreadFdCeilingTest's 988.
 * The pool maximum must be MAX_FLOWS, and a full pool must refuse the flow with a RST like the full flow table does.
 */
class ThreadChurnTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src() = File("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt").readText().replace(Regex("\\s+"), "")

    @Test fun poolMaximumIsTheFlowCapNotIntMax() {
        val s = src()
        assertFalse("pool still unbounded", s.contains("ThreadPoolExecutor(0,Int.MAX_VALUE,"))
        assertTrue(s.contains("ThreadPoolExecutor(0,MAX_FLOWS,10L,"))
    }

    @Test fun aFullPoolRefusesTheFlowWithARstAndDropsItFromTheTable() {
        val s = src()
        val exec = s.substringAfter("pool.execute{worker(nf)}")
        /* from the Rejected catch to its own return, not a fixed number of characters: a longer comment or one more statement before it must not cut the pin */
        val rej = SrcPin.between(exec, "catch(e:java.util.concurrent.RejectedExecutionException){", "EMPTY,0,0);return")
        assertTrue(rej.contains("flows.remove(k,nf);sendSeg(nf,0,(seq+1)andMASK,F_RSTorF_ACK"))
    }

    @Test fun aKilledDnsFlowDoesNotStartAnotherResolve() {
        val s = src()
        val loop = s.substringAfter("privatefundnsFlow(f:Flow){").substringBefore("privatefunsendFinAndRst")
        assertTrue("dead flow still resolves its next queued message", loop.contains("for(minmsgs){if(f.dead)return"))
    }

    @Test fun theModelCeilingStillHoldsWithTheCap() {
        /* workers <= MAX_FLOWS (pool) and one upload pump per worker: 2 x 256 threads, the number ThreadFdCeilingTest already counts */
        assertTrue(TcpBridge.MAX_FLOWS * 2 == 512)
    }
}
