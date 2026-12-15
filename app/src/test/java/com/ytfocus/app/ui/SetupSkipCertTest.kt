package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Setup step 2 had no exit: a device where the CA cannot be installed (MDM, no screen lock) was stuck in the wizard forever.
 * RED: stepFor has no skippedCert parameter (compile error); step 2 has no setup_skip action. Existing strings only. NOT compiled, NOT run.
 */
class SetupSkipCertTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(): String {
        val f = listOf(File("src/main/java/com/ytfocus/app/ui/SetupScreen.kt"), File("app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt")).first { it.isFile }
        return f.readText().replace(Regex("\\s+"), "")
    }

    @Test fun skippedCertLeavesStep2() {
        assertEquals(SetupFlow.VPN, SetupFlow.stepFor(true, false, false, true, false, skippedCert = true))
        /* screen 1 also holds the battery exemption: with it pending the wizard is still on NOTIF */
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(true, false, false, false, false, skippedCert = true))
        /* the battery exemption is on screen 1 now, so with it pending the wizard is on NOTIF */
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(true, false, true, false, false, skippedCert = true))
        assertEquals(SetupFlow.DONE, SetupFlow.stepFor(true, false, true, false, true, skippedCert = true))
    }
    @Test fun notSkippedStaysOnStep2() {
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(true, false, false, true, false))
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(true, false, true, true, false, skippedCert = false))
    }
    @Test fun step1AndStep4Unchanged() {
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(false, false, false, false, false, skippedCert = true))
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(false, false, false, true, false, skippedNotif = true))
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(true, true, true, false, false))
        assertEquals(SetupFlow.DONE, SetupFlow.stepFor(true, true, true, false, true))
    }
    @Test fun installedCertIgnoresTheSkip() {
        assertEquals(SetupFlow.VPN, SetupFlow.stepFor(true, true, false, true, false, skippedCert = true))
    }
    @Test fun homeSaysNeedsCertAfterTheSkip() {
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(running = true, certInstalled = false, paused = false, warnNoPages = false))
    }
    @Test fun step2OffersSkipAndItSurvivesRecreate() {
        val s = src()
        assertTrue(s.contains("varskippedCertbyrememberSaveable{mutableStateOf(false)}"))
        val step2 = s.substringAfter("2->{").substringBefore("3->{")
        assertTrue("step 2 has the skip action", step2.contains("Action(stringResource(R.string.setup_skip_cert)){onSkip()}"))
        assertTrue("the skip label says YouTube will not be filtered", step2.contains("setup_skip_cert"))
        assertTrue("a line under it says the certificate can come later", step2.contains("Label(stringResource(R.string.setup_skip_cert_note)"))
        assertTrue(s.contains("SetupFlow.stepFor(notif,cert,running,battery,skippedBattery||first.skipBattery,skippedNotif||first.skipNotif,skippedCert||first.skipCert)"))
        assertTrue(s.contains("step==SetupFlow.CERT->skippedCert=true"))
    }
}
