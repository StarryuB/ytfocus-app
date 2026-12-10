package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Consent dialog (VpnService.prepare) result: RESULT_OK starts the filter, anything else (RESULT_CANCELED = the user refused) shows vpn_denied and
   never reopens the dialog by itself. The result comes through the Activity Result API launcher, which survives a rotation while the dialog is
   open, so the "denied" note must survive it too (rememberSaveable, not remember). */
class ConsentFlowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val home = File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").readText()

    @Test fun resultPolicy() {
        assertEquals(ConsentResult.GRANTED, ConsentPolicy.of(android.app.Activity.RESULT_OK))
        assertEquals(ConsentResult.DENIED, ConsentPolicy.of(android.app.Activity.RESULT_CANCELED))
        assertEquals(ConsentResult.DENIED, ConsentPolicy.of(42))
    }
    @Test fun deniedNoteSurvivesRotation() {
        assertTrue(home.contains("var denied by rememberSaveable"))
        assertFalse(home.contains("var denied by remember {"))
    }
    @Test fun dialogIsOnlyLaunchedFromTheButton() {
        assertEquals(1, Regex("vpnPerm\\.launch\\(").findAll(home).count())
    }
    @Test fun callbackUsesThePolicy() {
        assertTrue(home.contains("ConsentPolicy.of(res.resultCode)"))
    }
}
