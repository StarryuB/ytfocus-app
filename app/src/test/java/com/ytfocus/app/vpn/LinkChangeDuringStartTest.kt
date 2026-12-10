package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* The network can gain or lose IPv4 between underlyingHasV4() (the tun is built for it) and tunRunning=true. The link callback's first events arrive during
   registration, update latestLinkV4 and return at `!tunRunning` inside checkRebuild(), so no rebuild would ever be asked for. The start calls checkRebuild()
   once more right after tunRunning=true. */
class LinkChangeDuringStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { svc.filterNot { it.isWhitespace() } }

    @Test fun aChangeInTheWindowNeedsARebuild() {
        assertTrue(VpnPlan.needsRebuild(established = true, now = false))
        assertTrue(VpnPlan.needsRebuild(established = false, now = true))
        assertFalse(VpnPlan.needsRebuild(established = true, now = true))
    }
    @Test fun theStartChecksRightAfterTunRunningIsTrue() {
        val i = flat.indexOf("tunRunning=true"); assertTrue(i >= 0)
        assertTrue(flat.substring(i).startsWith("tunRunning=truelatestLinkV4=underlyingHasV4()checkRebuild()"))
    }
    @Test fun theCheckIsTheSameFunctionAsTheCallbackAndThePoll() {
        assertTrue(flat.contains("privatefuncheckRebuild()"))
        assertTrue(flat.contains("latestLinkV4=linkHasV4(lp)checkRebuild()"))
        assertTrue("definition, callback, poll, start", Regex("checkRebuild\\(\\)").findAll(flat).count() >= 4)
    }
    @Test fun theCheckStillIgnoresAStoppedOrNotYetRunningTunnel() {
        val gap = SrcPin.between(flat, "privatefuncheckRebuild()", "if(stopRequested||!tunRunning)return")
        assertFalse("another block sits before the guard", gap.contains("}"))
    }
}
