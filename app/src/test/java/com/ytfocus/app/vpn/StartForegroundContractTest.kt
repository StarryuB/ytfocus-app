package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/* A second START intent to a run that is up returns StartGate.Step.NOTHING without calling startForeground. That is safe only while "the tunnel is up" implies "the service is already foreground":
   AOSP ActiveServices.sendServiceArgsLocked: `if (r.fgRequired && !r.fgWaiting) { if (!r.isForeground) { scheduleServiceForegroundTransitionTimeoutLocked(r); } else { /* "Service already foreground; no new timeout" */ r.fgRequired = false; } }`
   (same text in android12-release, android13-release, android14-release and main). Official docs say the 5 s apply "after the service is created" (developer.android.com/about/versions/oreo/android-8.0-changes). This test pins the ordering the argument depends on. */
class StartForegroundContractTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }

    @Test fun theOpenPathGoesForegroundBeforeTheTunnelExists() {
        val fg = svc.indexOf("if(!startForegroundCompat(buildRunningNotification(nm))){")
        val est = svc.indexOf("builder.establish()")
        assertTrue("startForeground call found", fg > 0); assertTrue("establish found", est > 0)
        assertTrue("startForeground comes before establish(), so vpnInterface != null implies foreground", fg < est)
    }

    @Test fun theNothingReturnComesAfterTheStopRefreshAndWatchdogBranchesAndBeforeTheOpenPath() {
        val nothing = svc.indexOf("StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING")
        val fg = svc.indexOf("if(!startForegroundCompat(buildRunningNotification(nm))){")
        assertTrue(nothing in 1 until fg)
        assertTrue("the NOTHING branch itself does not start foreground", !SrcPin.between(svc, "StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING", "tearDownGate.rearm()").contains("startForeground"))
    }
}
