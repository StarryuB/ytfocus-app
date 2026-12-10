package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Pins for docs/START_PATHS.md. Guards on the base, not RED: the start paths held up when read. */
class StartPathsPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }
            .readText().filterNot { it.isWhitespace() }
    }
    private val start: String by lazy { flat.substringAfter("overridefunonStartCommand(").substringBefore("/*dataSyncis") }

    @Test fun aSecondStartIntentReturnsBeforeItTouchesTheRunState() {
        val nothing = start.indexOf("StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING")
        assertTrue(nothing >= 0)
        assertTrue("before the once-per-run gate is re-armed", nothing < start.indexOf("tearDownGate.rearm()"))
        assertTrue("before a new generation starts", nothing < start.indexOf("startGen.incrementAndGet()"))
        assertTrue("before the pool is replaced", nothing < start.indexOf("valoldPool=dnsPool"))
    }

    @Test fun noThreadIsStartedBeforeTheTunIsEstablished() {
        val est = start.indexOf("builder.establish()")
        assertTrue(est > 0)
        assertFalse("onStartCommand runs on the main thread, so two start intents are serial: keep the opening path single-threaded", start.substring(0, est).contains("thread("))
    }

    @Test fun missingConsentNotifiesDisarmsAndFailsBeforeAnyEstablish() {
        val c = start.indexOf("VpnService.prepare(this)!=null")
        val est = start.indexOf("builder.establish()")
        assertTrue(c in 0 until est)
        val blk = start.substring(c, est)
        val a = blk.indexOf("notifyConsentMissing()"); val b = blk.indexOf("StartGate.disarmsWatchdogForConsent("); val d = blk.indexOf("failStart(fromWatchdog,fromBoot)")
        assertTrue("alert, disarm, then the one way out: $a $b $d", a in 0 until b && b < d)
        assertTrue(blk.contains("returnSTART_NOT_STICKY"))
        assertTrue(StartGate.disarmsWatchdogForConsent(consentMissing = true))
    }

    @Test fun aSystemStartWithoutConsentIsNotRetriedAndAlertsUnderLockdown() {
        /* the consent path disarms first, so the policies see armed = false */
        assertNull(StartFailPolicy.retryDelayMs(armed = false, fromWatchdog = false, fromBoot = false, systemStart = true))
        assertTrue(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = false, systemStart = true))
        assertFalse(StartFailPolicy.lockdownAlert(lockdown = false, fromWatchdog = false, armed = false, systemStart = true))
    }

    @Test fun aNetworkChangeDuringAStartIsCheckedAfterTheTunRunsAndAgainAfterTheWatchdogIsArmed() {
        val tail = start.substringAfter("tunRunning=true").substringBefore("returnSTART_STICKY")
        assertEquals("one check right after tunRunning, one after arm", 2, Regex("checkRebuild\\(\\)").findAll(tail).count())
        assertTrue(tail.indexOf("Watchdog.arm(this,") in 0 until tail.lastIndexOf("checkRebuild()"))
        assertTrue("a start that a tearDown ended meanwhile closes what it opened", Regex("StartRace\\.startStillCurrent\\(").findAll(start).count() >= 2)
    }

    @Test fun anUnknownNetworkBuildsTheDualStackTunAndAnIpv4ChangeRebuilds() {
        assertTrue(VpnPlan.dualStackFor(known = false, hasV4 = false))
        assertTrue(VpnPlan.dualStackFor(known = true, hasV4 = true))
        assertFalse(VpnPlan.dualStackFor(known = true, hasV4 = false))
        assertTrue(VpnPlan.needsRebuild(established = false, now = true))
        assertFalse(VpnPlan.needsRebuild(established = true, now = true))
        /* a link change never rebuilds with the watchdog off or after a Stop */
        assertFalse(RebuildGate.shouldTearDownOnLinkChange(armed = false, established = false, now = true, stopRequested = false))
        assertFalse(RebuildGate.shouldTearDownOnLinkChange(armed = true, established = false, now = true, stopRequested = true))
        assertTrue(RebuildGate.shouldTearDownOnLinkChange(armed = true, established = false, now = true, stopRequested = false))
    }

    @Test fun theFirstNetworkReportOfARunResetsNothingElseThanTheCaches() {
        val p = NetChange.plan(prev = null, now = 1L)
        assertTrue(p.dropOrigins && p.resetDns)
        assertFalse(p.closeUdp || p.resetTcp || p.resetProxyLive)
    }
}
