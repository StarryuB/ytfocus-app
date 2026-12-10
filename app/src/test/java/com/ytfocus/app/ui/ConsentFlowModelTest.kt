package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import com.ytfocus.app.vpn.NotifTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* Consent paths (first run, revoke, other VPN, CANCELED, rotation, alert tap). Model: tools/consent-flow-model.py. ConsentFlowTest already pins the result policy,
   the rotation-safe `denied`, "dialog only from the button" and "callback uses the policy"; this file adds what it does not cover. */
class ConsentFlowModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt") }
    private val main: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/MainActivity.kt") }

    /** RED by reading until startFilter clears `denied` (SetupScreen.onVpn already does). Without it a refusal from an earlier attempt shows "vpn_denied" after a later start that needed no dialog, once the filter stops. */
    @Test fun homeStartClearsAnEarlierRefusal() {
        val b = SrcPin.between(home, "valstartFilter:()->Unit={", "LaunchedEffect(NotifTargets.startRequested")
        assertTrue("startFilter must reset denied before it asks or starts", b.contains("denied=false"))
    }

    /** The alert tap runs the start path once, only after setup, only while the filter is off. */
    @Test fun alertTapStartsOnlyWhenSetupIsDoneAndTheFilterIsOff() {
        assertTrue(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = true, running = false))
        assertFalse(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = false, running = false))
        assertFalse(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = true, running = true))
        assertFalse(NotifTargets.launchAction("stop", setupDone = true, running = false))
        assertFalse(NotifTargets.launchAction(null, setupDone = true, running = false))
    }

    /** A rotation or a second delivery must not start again: onCreate reads the extra only on a fresh start, and the extra is removed when read. */
    @Test fun alertExtraIsReadOnceAndNotAfterRotation() {
        assertTrue(main.contains("if(savedInstanceState==null)takeStartExtra(intent)"))
        assertTrue(SrcPin.between(main, "privatefuntakeStartExtra(intent:Intent){", "overridefunonCreate").contains("intent.removeExtra(NotifTargets.EXTRA_ACTION)"))
    }

    /** The refusal line and its retry are the same for the user's own CANCELED and for the service's consent-missing error. */
    @Test fun refusalLineIsSharedBetweenTheDialogAndTheService() {
        assertEquals(com.ytfocus.app.R.string.vpn_denied, startErrorLine(running = false, denied = true, lastErrorId = null))
        assertEquals(com.ytfocus.app.R.string.vpn_denied, startErrorLine(running = false, denied = false, lastErrorId = com.ytfocus.app.R.string.vpn_denied))
    }

    /** RED by reading until the dialog launch is guarded: a device without the system VPN confirmation activity throws ActivityNotFoundException from launch(), which today ends the app. */
    @Test fun homeGuardsAMissingConsentDialog() {
        val b = SrcPin.between(home(), "valstartFilter:()->Unit={", "LaunchedEffect(NotifTargets.startRequested")
        assertTrue(b.contains("UiStart.call({vpnPerm.launch(prep)},{noDialog=true})"))
    }
    @Test fun setupGuardsAMissingConsentDialog() {
        val b = SrcPin.between(SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt"), "onVpn={", "onBattery={")
        assertTrue(b.contains("UiStart.call({vpnLauncher.launch(prep)},{vpnFailed=true})"))
    }
    private fun home() = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")

    /** A start request left by an alert tap while another screen was open is taken when Home returns, even if the filter runs by then. The service ignores that second start intent (StartGate.step NOTHING comes before any rebuild: pinned by ytf-ServicePinsTest and NotifL10nTest), so this pins the guard the path depends on. */
    @Test fun aLateStartRequestIsAnsweredByTheServiceGuard() {
        val svc = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        assertTrue(svc.indexOf("StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING") in 1 until svc.indexOf("tearDownGate.rearm()"))
    }

    @Test fun noConsentScreenOnTheDeviceShowsTheFailedLineUntilTheFilterRuns() {
        assertEquals(com.ytfocus.app.R.string.vpn_failed, startErrorLine(running = false, denied = false, lastErrorId = null, noDialog = true))
        assertEquals(null, startErrorLine(running = true, denied = false, lastErrorId = null, noDialog = true))
        assertEquals(com.ytfocus.app.R.string.vpn_denied, startErrorLine(running = false, denied = true, lastErrorId = null))
    }

    /** RED by reading until the late start request is dropped when the filter already runs. */
    @Test fun lateStartRequestIsDroppedWhenTheFilterRuns() {
        assertTrue(home().contains("LaunchedEffect(NotifTargets.startRequested.value){if(NotifTargets.takeStartRequest()&&!isRunning)startFilter()}"))
    }

    /** RED by reading until the lockdown alert's Intent carries NEW_TASK: PendingIntent.getActivity starts it outside an activity (developer.android.com/reference/android/app/PendingIntent: "you must use the Intent.FLAG_ACTIVITY_NEW_TASK launch flag"). */
    @Test fun lockdownAlertIntentHasNewTask() {
        val w = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt")
        assertTrue(w.contains("target=Intent(android.provider.Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))"))
    }
}
