package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Test

/** model-vs-device: the model tests (BootLifecycleModelTest, VpnWatchdogModelTest, VpnStopPathsModelTest, Http1PoolModelTest, Http1HeaderModelTest, DnsPipelineModelTest) drive the pure policy functions
 *  the way the service drives them. If production stops calling a policy, or calls it with the arguments in another order, the model stays green on a path the app no longer takes.
 *  This pins the call sites the models copy: the production call, argument for argument, and how many there are. Comments are dropped and whitespace is removed (SrcPin). */
class ModelWiringPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
    private val wd = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt")
    private val http = SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Http1.kt")
    private val bridge = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt")

    private fun pin(src: String, call: String, times: Int, who: String) =
        assertEquals("$who: production call '$call' x$times (model copies this argument order)", times, SrcPin.count(src, call))

    /** BootLifecycleModelTest.start(): same gate, same retry and alert arguments, same crash and rebuild inputs as the service. */
    @Test fun theServiceCallsTheStartAndStopPoliciesTheWayTheLifecycleModelDoes() {
        val w = "BootLifecycleModelTest"
        pin(svc, "StartGate.watchdogStartAllowed(fromWatchdog,Watchdog.isArmed(this))", 1, w)
        pin(svc, "StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING", 1, w)
        pin(svc, "StartFailPolicy.retryDelayMs(Watchdog.isArmed(this),fromWatchdog,fromBoot,noBrowser,stopRequested,startedBySystem)", 1, w)
        pin(svc, "StartFailPolicy.staleRetryDelayMs(Watchdog.isArmed(this),fromWatchdog,fromBoot,stopRequested,startedBySystem)", 1, w)
        pin(svc, "StartFailPolicy.lockdownAlert(AlwaysOn.status(this,packageName).lockdown,fromWatchdog,Watchdog.isArmed(this),fromBoot,startedBySystem)", 1, w)
        pin(svc, "CrashRestart.delayMs(Watchdog.isArmed(this),isRunning.value,stopRequested,Watchdog.downCount(this),runCatching{AlwaysOn.status(this,packageName).lockdown}.getOrDefault(false))", 2, w)
        pin(svc, "RebuildGate.shouldTearDownOnLinkChange(Watchdog.isArmed(this),establishedDualStack,latestLinkV4,stopRequested)", 1, w)
        pin(svc, "StopPolicy.shouldWarnOnRevoke(stopRequested,isRunning.value,vpnInterface!=null)", 1, w)
        pin(svc, "StopPolicy.shouldWarn(stopRequested,isRunning.value)", 1, w)
        pin(svc, "TaskRemovedPolicy.rescheduleMs(isRunning.value,stopRequested,Watchdog.isArmed(this))", 1, w)
    }

    /** VpnWatchdogModelTest computes the worst off time from these three; the watchdog must be the one that uses them. */
    @Test fun theWatchdogUsesTheTimingFunctionsTheWatchdogModelMeasures() {
        for (call in listOf("WatchdogBackoff.delayMs(", "WatchdogInterval.plan(", "LockdownEscape.shouldAlert(", "bootRestartDelayMs(")) {
            assertEquals("VpnWatchdogModelTest: Watchdog.kt must call $call", true, SrcPin.count(wd, call) >= 1)
        }
    }

    /** Http1PoolModelTest drives the readers "the way relayImpl does": the three pool decisions and the two readers must be called with the inputs the model passes. */
    @Test fun theRelayPoolsAnOriginSocketOnlyThroughMayPoolWithTheModelsInputs() {
        val w = "Http1PoolModelTest"
        pin(http, "mayPool(originAlive,chunkedIn?.eofAtEnd==true,srvIn.available())", 3, w)
        pin(http, "ChunkedIn(srvIn){originAlive=false}", 1, w)
        pin(http, "LimitedIn(srvIn,contentLen)", 1, w)
    }

    /** Http1HeaderModelTest checks requestContentLength and readRequestBody directly: the relay must read the request framing through them. */
    @Test fun theRelayFramesTheRequestThroughTheFunctionsTheHeaderModelChecks() {
        val w = "Http1HeaderModelTest"
        pin(http, "requestContentLength(reqHeaders)", 1, w)
        pin(http, "readRequestBody(reqHeaders,clientIn", 1, w)
    }

    /** DnsPipelineModelTest: the DNS-over-TCP flow answers through DnsTcpAnswer.answer and frames with the DNS_QUERY_MAX cap the model uses. */
    @Test fun theTcpDnsFlowUsesTheAnswerOrderAndTheFramerCapOfTheDnsModel() {
        val w = "DnsPipelineModelTest"
        pin(bridge, "DnsTcpFramer(DNS_QUERY_MAX)", 1, w)
        pin(bridge, "DnsTcpAnswer.answer(m,privateDnsHost,dnsResolver)", 1, w)
    }
}
