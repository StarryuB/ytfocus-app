package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Status page, Setup wizard and Certificate screen across a rotation or process death (docs/STATUS_PAGE_TAIL_AUDIT.md).
 * NOT COMPILED, NOT RUN (gradle is paused); the node check is tools/status-page-tail-audit.js.
 */
class StatusTailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val stat = home.substring(home.indexOf("funStatusPage("), home.indexOf("privatefunAttentionRow"))
    private val setup = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt")
    private val cert = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/CertScreen.kt")

    @Test fun permanentNotificationRefusalHasASettingsPath() {
        assertTrue(setup.contains("varnotifDeniedCountbyrememberSaveable{mutableStateOf(0)}"))
        assertTrue(setup.contains("{granted->if(!granted)notifDeniedCount++;tick++}"))
        assertTrue(setup.contains("if(notifDeniedCount>=2)Row("))
        assertTrue(setup.contains("Action(stringResource(R.string.setup_open_settings)){onNotifSettings()}"))
        assertTrue(setup.contains("ACTION_APP_NOTIFICATION_SETTINGS") && setup.contains("EXTRA_APP_PACKAGE") && setup.contains("ACTION_APPLICATION_DETAILS_SETTINGS"))
    }

    @Test fun wizardFlagsSurviveARotation() {
        for (v in listOf("skippedBattery", "skippedNotif", "certFallback", "skippedCert", "certFailed", "exportFailed", "vpnDenied", "vpnDeniedCount", "vpnFailed"))
            assertTrue("$v must be rememberSaveable", setup.contains("var" + v + "byrememberSaveable"))
    }

    @Test fun statusTryAgainFlagSurvivesARotation() {
        assertTrue(stat.contains("varretriedbyrememberSaveable{mutableStateOf(false)}"))
        assertTrue(stat.contains("if(!filtersBad&&retried){retried=false;if(tryHeld)runCatching{backFocus.requestFocus()}"))
    }

    @Test fun certificateScreenRereadsOffMainAndKeepsItsErrorLines() {
        assertTrue(cert.contains("Lifecycle.Event.ON_RESUME)tick++"))
        assertTrue(cert.contains("value=withContext(Dispatchers.IO){com.ytfocus.app.proxy.isCaInstalledOrNull(ctx.applicationContext)}"))
        assertTrue(cert.contains("varfailedbyrememberSaveable") && cert.contains("varexportFailedbyrememberSaveable"))
    }
}
