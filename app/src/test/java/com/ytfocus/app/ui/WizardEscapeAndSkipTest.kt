package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/wizard-fix (2026-12-14): three first-run defects found by walking the flow against the code, each one about what a device does,
 * not about the step table:
 * 1. the VPN step (3) had no way out. establish() returning null (another VPN holds the device, a policy blocks it, no tun) left the
 *    user on "Could not start the VPN on this device" with only Turn on: no Home, no Settings, no language, nothing but Back out of the app.
 * 2. a skip lived in rememberSaveable only: closing the app (Back) or a kill dropped it and the next open asked the same question again.
 * 3. MainActivity asked for notifications on every open while setupDone && not granted, so a Not now on step 1 met the same dialog again
 *    on Home, right after finishing.
 * Source pins plus the one pure rule; nothing here ran on a device (the rig run is the companion evidence).
 */
class WizardEscapeAndSkipTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf(File("src/main/java/com/ytfocus/app/$p"), File("app/src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText()
    private fun flat(p: String) = src(p).replace(Regex("\\s+"), "")
    private fun tst(p: String) = listOf(File("src/test/java/com/ytfocus/app/$p"), File("app/src/test/java/com/ytfocus/app/$p")).first { it.isFile }.readText()

    /** SetupBody's step 3 block. */
    private fun step3(): String {
        val body = src("ui/SetupScreen.kt").substringAfter("internal fun SetupBody(")
        return body.substring(body.indexOf("\n            3 -> {"), body.indexOf("\n            else -> BigButton("))
    }

    @Test fun vpnStepOffersAWayOutOnlyAfterARefusalOrAFailedStart() {
        val s3 = step3()
        assertTrue("the escape is conditioned on a refusal or a failed start", s3.contains("if (vpnDenied || vpnFailed || serviceError != null)"))
        assertTrue("it finishes the setup instead of leaving the step half-applied", s3.contains("Action(stringResource(R.string.setup_skip)) { onFinish() }"))
        assertEquals("one escape, not a second row of buttons", 1, Regex("""R\.string\.setup_skip\)\) \{ onFinish\(\) \}""").findAll(s3).count())
        /* the normal path is unchanged: one big button and no skip before a start was attempted */
        assertTrue(s3.contains("BigButton(stringResource(R.string.setup_start)) { onVpn() }"))
        assertFalse("nothing is skipped before a start was attempted", s3.substringBefore("if (vpnDenied || vpnFailed || serviceError != null)").contains("setup_skip"))
    }

    @Test fun theEscapeGoesThroughTheSameFinishPathAsTheDoneStep() {
        /* onFinish -> markSetupDone -> Home: Home keeps the Turn on button and the error line (HomeScreen startError) */
        val s = flat("ui/SetupScreen.kt")
        assertTrue("markSetupDone is one place", s.contains("privatefunmarkSetupDone(ctx:Context){"))
        assertTrue("finishing spends the skips", s.contains("SetupFlow.finishSkips(ctx)"))
        assertTrue("the escape uses the same finish callback as the done step", s.contains("onFinish={scope.launch(Dispatchers.IO){markSetupDone(ctx)"))
    }

    @Test fun aSkipIsWrittenToDiskAndReadBackOnTheNextOpen() {
        val s = flat("ui/SetupScreen.kt")
        for (k in listOf("Notif", "Battery", "Cert")) {
            val up = k.uppercase()
            assertTrue("$k is stored when skipped", s.contains("LaunchedEffect(skipped$k){if(skipped$k)SetupFlow.markSkipped(ctx,SetupFlow.Skip.$up)}"))
        }
        assertTrue("the IO snapshot reads the stored skips", s.contains("SetupFlow.skipped(ctx,SetupFlow.Skip.NOTIF)"))
        assertTrue("and the step honours them without a wrong frame first", s.contains("skippedCert||first.skipCert"))
    }

    @Test fun thePostSetupNotificationAskRespectsTheWizardSkip() {
        assertFalse("skipped on step 1: no ask on Home", SetupFlow.shouldAskNotifications(skippedNotif = true, asked = false))
        assertTrue("a fresh install that never saw the step is asked once", SetupFlow.shouldAskNotifications(skippedNotif = false, asked = false))
        assertFalse("asked once per install", SetupFlow.shouldAskNotifications(skippedNotif = false, asked = true))
        val m = flat("MainActivity.kt")
        assertTrue(m.contains("SetupFlow.shouldAskNotifications(this@MainActivity)"))
        assertTrue(m.contains("SetupFlow.markNotifAsked(this@MainActivity)"))
    }

    @Test fun storedSkipsAreOnlySpentByFinishingTheSetup() {
        val flow = flat("ui/SetupFlow.kt")
        assertEquals("finishSkips is defined in SetupFlow once", 1, Regex("funfinishSkips\\(").findAll(flow).count())
        assertTrue(flow.contains("funskipped(ctx:Context,which:Skip)"))
        assertTrue(flow.contains("funmarkSkipped(ctx:Context,which:Skip)"))
        /* the notification skip is turned into "already asked", not dropped: dropping it asked the same dialog on Home */
        assertTrue("the notif skip becomes asked", flow.contains("remove(SKIP_NOTIF).putBoolean(NOTIF_ASKED,true)"))
        assertFalse("no plain clear of every skip is left", flow.contains("remove(SKIP_NOTIF).remove(SKIP_BATTERY)"))
    }
}
