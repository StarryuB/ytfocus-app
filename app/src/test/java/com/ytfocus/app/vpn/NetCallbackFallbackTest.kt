package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class NetCallbackFallbackTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/" + p) }.first { it.exists() }.readText().replace(Regex("\\s+"), "")
    @Test fun pollIsSixtySeconds() = assertEquals(60_000L, NetPollPolicy.POLL_MS)
    @Test fun registrationFailureStartsThePollAndTheCallbackSharesTheCheck() {
        val s = flat("YtVpnService.kt")
        assertTrue(s.contains("registrationfailed;pollingthelinkinstead\",e);startNetPoll()}"))
        assertTrue(s.contains("latestLinkV4=linkHasV4(lp)checkRebuild()"))
        assertTrue(s.split("checkRebuild()").size - 1 >= 3)   /* definition, callback, poll */
        assertTrue(s.contains("Thread.sleep(NetPollPolicy.POLL_MS)if(!epoch.isCurrent(ep)||!tunRunning)break"))
    }
}
