package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* The app-op behind VpnService.prepare() decides whether a start is worth trying. Android resets that op
   after a reboot for an app that is not the always-on VPN, and the unused-app revocation does the same;
   the filter is then off while the user believes it is on. Modes are AppOpsManager's: 0 allowed,
   1 ignored, 2 errored, 3 default. */
class ConsentGateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun onlyABlockedModeCountsAsReset() {
        assertEquals(ConsentGate.Op.GRANTED, ConsentGate.op(ConsentGate.MODE_ALLOWED))
        assertEquals(ConsentGate.Op.RESET, ConsentGate.op(ConsentGate.MODE_IGNORED))
        assertEquals(ConsentGate.Op.RESET, ConsentGate.op(ConsentGate.MODE_ERRORED))
    }

    /* MODE_DEFAULT is not proof of a reset (the default for this op is allow) and an unreadable mode is
       unknown: both must reach the service's own prepare() check instead of skipping the start. */
    @Test fun defaultAndUnreadableModesAreNotAReset() {
        assertEquals(ConsentGate.Op.UNKNOWN, ConsentGate.op(3))
        assertEquals(ConsentGate.Op.UNKNOWN, ConsentGate.op(7))
        assertEquals(ConsentGate.Op.UNKNOWN, ConsentGate.op(-1))
        assertEquals(ConsentGate.Op.UNKNOWN, ConsentGate.op(null))
    }

    @Test fun aBlockedOpSkipsTheStartAndEverythingElseStarts() {
        assertEquals(ConsentGate.Verdict.WAIT, ConsentGate.verdict(ConsentGate.Op.RESET))
        assertEquals(ConsentGate.Verdict.START, ConsentGate.verdict(ConsentGate.Op.GRANTED))
        assertEquals(ConsentGate.Verdict.START, ConsentGate.verdict(ConsentGate.Op.UNKNOWN))
    }

    @Test fun theProbeOnlyRunsWhileTheOpIsBlocked() {
        assertEquals(ConsentGate.PROBE_MS, ConsentGate.probeDelayMs(ConsentGate.Op.RESET))
        assertNull(ConsentGate.probeDelayMs(ConsentGate.Op.GRANTED))
        assertNull(ConsentGate.probeDelayMs(ConsentGate.Op.UNKNOWN))
    }

    /* A quarter of an hour: long enough that a blocked consent costs four binder reads an hour, short enough
       that a consent the user gave back in Settings comes back on its own. */
    @Test fun theProbeIsAQuarterOfAnHour() {
        assertEquals(15 * 60_000L, ConsentGate.PROBE_MS)
        assertTrue("the probe is longer than the 60 s watchdog tick, so a blocked consent costs four reads an hour at most", ConsentGate.PROBE_MS > 60_000L)
    }

    /* The retry is disarmed on a missing consent, but the user's "on" is not: the reboot, the update, the app
       opening and the probe all bring the filter back once the op allows it. */
    @Test fun aMissingConsentDisarmsTheRetryAndKeepsTheChoice() {
        assertTrue(StartGate.disarmsWatchdogForConsent(consentMissing = true))
        assertFalse(StartGate.disarmsWatchdogForConsent(consentMissing = false))
    }
}
