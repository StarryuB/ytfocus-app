package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/* NOT COMPILED, NOT RUN. The pure rules behind the alerts, plus pins on the wiring. */
class AlertsFixTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun src(p: String) = File("src/main/java/com/ytfocus/app/$p").readText().replace(Regex("\\s+"), "")

    @Test fun aStartedFilterClearsTheStoppedAndTheConsentAlert() {
        assertEquals(listOf(2, 3), StopAlert.alertsToClear(started = true))
    }

    @Test fun aFailedStartClearsNothing() {
        assertEquals(emptyList<Int>(), StopAlert.alertsToClear(started = false))
    }

    @Test fun theLockdownAndNoAlarmAlertsAreNotClearedByAStart() {
        val ids = StopAlert.alertsToClear(started = true)
        assertFalse(StopAlert.LOCKDOWN_ID in ids)
        assertFalse(StopAlert.NOALARM_ID in ids)
    }

    @Test fun theStartExtraStartsOnceWhenSetupIsDoneAndTheFilterIsOff() {
        assertTrue(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = true, running = false))
    }

    @Test fun noStartWhenRunningOrBeforeSetupOrWithAnyOtherValue() {
        assertFalse(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = true, running = true))
        assertFalse(NotifTargets.launchAction(NotifTargets.ACTION_START, setupDone = false, running = false))
        assertFalse(NotifTargets.launchAction(null, setupDone = true, running = false))
        assertFalse(NotifTargets.launchAction("", setupDone = true, running = false))
        assertFalse(NotifTargets.launchAction("stop", setupDone = true, running = false))
        assertFalse(NotifTargets.launchAction("START", setupDone = true, running = false))
    }

    @Test fun everyAlertTextGetsTheBigStyleWhenItHasText() {
        assertTrue(StopAlert.alertNeedsBig("Bộ lọc đã tắt. Chạm để bật lại."))
        assertFalse(StopAlert.alertNeedsBig(""))
    }

    @Test fun theStartRequestAndTheScreenUseDifferentPendingIntentCodes() {
        assertTrue(NotifTargets.requestCodeFor(NotifTargets.HOME) != NotifTargets.START_REQUEST_CODE)
        assertTrue(NotifTargets.requestCodeFor(NotifTargets.CERT) != NotifTargets.START_REQUEST_CODE)
        assertTrue(NotifTargets.requestCodeFor(NotifTargets.STATUS) != NotifTargets.START_REQUEST_CODE)
    }

    @Test fun serviceClearsAlertsAfterRunningAndNotOnlyWhenTheWatchdogShowedOne() {
        val s = src("vpn/WatchdogRestart.kt")
        assertTrue(s.contains("funclear(ctx:Context){runCatching{valnm=ctx.getSystemService(Context.NOTIFICATION_SERVICE)asNotificationManager;for(idinalertsToClear(started=true))"))
    }

    @Test fun mainActivityRunsTheStartPathOnceAndDropsTheExtra() {
        val s = src("MainActivity.kt")
        assertTrue(s.contains("NotifTargets.launchAction("))
        assertTrue(s.contains("removeExtra(NotifTargets.EXTRA_ACTION)"))
    }

    @Test fun homeStartsThroughTheSameStartFilterAsTheBigButton() {
        val s = src("ui/HomeScreen.kt")
        assertTrue(s.contains("LaunchedEffect(NotifTargets.startRequested.value){if(NotifTargets.takeStartRequest()&&!isRunning)startFilter()}"))
    }

    @Test fun theStoppedAndConsentAlertsCarryTheStartTapAndTheBigStyle() {
        val svc = src("vpn/YtVpnService.kt")
        val stopped = svc.substringAfter("privatefunnotifyStoppedIfUnexpected(revoked:Boolean=false,ep:Int?=null)").substringBefore("privatefunnotifyConsentMissing()")
        val consent = svc.substringAfter("privatefunnotifyConsentMissing()").substringBefore("privatefunnotifyCaFailed()")
        for (b in listOf(stopped, consent)) {
            assertTrue(b.contains("NotifTargets.pending(this,NotifTargets.HOME,start=true)"))
            assertTrue(b.contains("Notification.BigTextStyle()"))
        }
        val w = src("vpn/WatchdogRestart.kt")
        assertTrue(w.contains("Notification.BigTextStyle()"))
        assertTrue(w.contains("funshow(ctx:Context)=post(ctx,ID,R.string.alert_stopped_title,R.string.alert_stopped_text,start=true)"))
    }
}
