package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStatusLineTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun onOnlyWhenRunningCertOkNotPausedAndPagesSeen() =
        assertEquals(StatusLine.ON, homeStatusLine(running = true, certInstalled = true, paused = false, warnNoPages = false))
    @Test fun runningWithoutCertNeedsTheCertificate() =
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(true, false, false, false))
    @Test fun runningButPausedNeedsTheCertificate() =
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(true, true, true, false))
    @Test fun runningWithNoPagesWarningIsOnIdle() =
        assertEquals(StatusLine.ON_IDLE, homeStatusLine(true, true, false, true))
    @Test fun stoppedIsOffWhatever() {
        assertEquals(StatusLine.OFF, homeStatusLine(false, false, true, true))
        assertEquals(StatusLine.OFF, homeStatusLine(false, true, false, false))
    }
    /* the store scan has not answered (first frame, or it stays unreadable): neither "on" (then maybe corrected) nor an accusation; the existing "Checking" text is used */
    @Test fun certNotCheckedYetIsCheckingNotOnAndNotAnAccusation() {
        assertEquals(StatusLine.CHECKING, homeStatusLine(true, null, false, false))
        assertEquals(StatusLine.CHECKING, homeStatusLine(true, null, false, true, proxy = true))
        assertEquals("not running is still off", StatusLine.OFF, homeStatusLine(false, null, false, false))
        assertEquals("a pause is known without the scan", StatusLine.NEEDS_CERT, homeStatusLine(true, null, true, false))
    }
    @Test fun checkingUsesTheExistingTextAndNoCheckIcon() {
        val f = listOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt", "app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt").map { java.io.File(it) }.first { it.exists() }
        val h = f.readText().replace(Regex("\\s+"), "")
        assertTrue(h.contains("StatusLine.CHECKING->R.string.cert_state_checking;StatusLine.OFF->R.string.vpn_stopped"))
        assertTrue(h.contains("elseif(isRunning&&statusLine!=StatusLine.CHECKING){Image(painterResource(R.drawable.ic_check)"))
    }
    @Test fun certProblemWinsOverIdle() =
        assertEquals(StatusLine.NEEDS_CERT, homeStatusLine(true, false, false, true))
}
