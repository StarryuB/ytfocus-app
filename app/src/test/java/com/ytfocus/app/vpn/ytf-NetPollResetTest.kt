package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * When the default-network callback cannot be registered, the 60 s poll is the only watcher. The callback path resets pooled origin sockets, UDP flows, TCP flows and live proxy sessions
 * on a switch (NetChange.plan, applyNet); a poll that only looks at IPv4 leaves them on the dead network until an idle limit of 5 to 30 minutes.
 * Read from the source, not run. RED on the commit before the fix: the poll never calls applyNet.
 */
class NetPollResetTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }

    @Test fun pollAppliesTheNetworkPlanWhenTheDefaultNetworkChanges() {
        val body = SrcPin.between(svc, "thread(name=\"ytfocus-netpoll\"", "catch(_:InterruptedException)")
        assertTrue("the poll must reset old-network sockets like the callback", body.contains("applyNet(NetChange.plan(prev,handle))"))
    }

    @Test fun pollStartsFromTheCurrentNetworkNotFromNone() {
        val head = SrcPin.between(svc, "privatefunstartNetPoll(){", "thread(name=\"ytfocus-netpoll\"")
        assertTrue("a switch inside the first poll step would look like a first report", head.contains("curNet=runCatching{"))
    }

    @Test fun pollStillReadsTheNetworkHandleFromTheActiveNetwork() {
        val body = SrcPin.between(svc, "thread(name=\"ytfocus-netpoll\"", "catch(_:InterruptedException)")
        assertTrue(body.contains("valhandle=cm.activeNetwork?.networkHandle"))
        assertTrue(body.contains("Thread.sleep(NetPollPolicy.POLL_MS)if(!epoch.isCurrent(ep)"))
    }
}
