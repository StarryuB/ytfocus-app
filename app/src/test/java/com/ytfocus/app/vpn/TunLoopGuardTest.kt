package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Static audit of TcpBridge, PacketGuard, PrivateDns and the tun loop that calls them (lane vpn-lifecycle3).
   TcpBridge.handle and PacketGuard check every length before they index (read line by line, no crash input found), flows and queues are bounded (the heap-scaled flow limit, the heap-scaled window rule, the first-flight cap), every wait has a timeout,
   sockets are closed idempotently. What is left is structural, in the loop that feeds them:
   1. runTunLoop had no guard per packet. An Exception from one packet (an ICMP or local-DNS write to a tun that is closing, any bug in the UDP or TCP code) left the loop, skipped its cleanup (sweeper, UDP NAT, TcpBridge flows
      and their sockets), and the tun thread's catch (Exception) only logged: the tunnel stayed up, nothing read it, isRunning stayed true, the watchdog saw a running service. Only an Error reached recoverAfterCrash.
   2. The cleanup after the loop was not in a finally. */
class TunLoopGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val flat by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").filterNot { it.isWhitespace() } }
    private fun between(a: String, b: String): String { val i = flat.indexOf(a); assertTrue("$a exists", i >= 0); val j = flat.indexOf(b, i + a.length); assertTrue("$b follows", j > i); return flat.substring(i, j) }

    @Test fun theDropLogSaysTheFirstFewAndThenEveryHundredth() {
        for (n in 1..5) assertTrue("#$n", DropLog.shouldLog(n))
        for (n in listOf(6, 7, 99, 101, 150)) assertFalse("#$n", DropLog.shouldLog(n))
        for (n in listOf(100, 200, 1000)) assertTrue("#$n", DropLog.shouldLog(n))
    }
    @Test fun aPacketThatThrowsIsDroppedNotFatal() {
        val loop = between("privatefunrunTunLoop(", "privatefunfilterDns(")
        val w = loop.indexOf("while(tunRunning){")
        assertTrue(w >= 0)
        assertTrue("the guarded part starts after the read and the IPv6 branch", loop.indexOf("try{valipi=PacketGuard.parse(buf,nRead)?:continue", w) > w)
        assertTrue("an Exception drops the packet and goes on", loop.contains("}catch(e:Exception){tunPacketFailed(e)}"))
        assertTrue("logged by the capped helper, class name only", flat.contains("DropLog.shouldLog("))
    }
    @Test fun theLoopCleanupRunsEvenWhenTheLoopThrows() {
        val loop = between("privatefunrunTunLoop(", "privatefunfilterDns(")
        val f = loop.indexOf("}finally{try{sweeper.shutdownNow()")
        assertTrue("sweeper, NAT, TcpBridge and the DNS pool are closed in a finally", f > 0)
        assertTrue(loop.indexOf("tcpBridge.shutdown()", f) > f && loop.indexOf("pool.shutdownNow()", f) > f)
    }
    @Test fun anExceptionEndingTheTunThreadRecoversLikeAnError() {
        val t = between("tunThread=thread(name=\"ytfocus-tun\"){", "Log.i(TAG,\"vpnestablished")
        val c = t.indexOf("catch(e:Exception){"); assertTrue(c >= 0)
        val next = t.indexOf("catch(", c + 5)
        assertTrue("the Exception branch calls recoverAfterCrash", t.substring(c, if (next > c) next else t.length).contains("recoverAfterCrash(\"tun\",tunEpoch)"))
    }
}
