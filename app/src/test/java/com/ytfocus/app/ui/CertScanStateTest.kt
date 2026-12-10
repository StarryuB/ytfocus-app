package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File

/* Observation 2: Home kept the last known cert state when a re-scan was unreadable, Status showed null. Both now call CertScanState.update. */
class CertScanStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Before fun fresh() { CertScanState.reset() }

    @Test fun anUnreadableScanKeepsWhatThePageKnew() {
        assertEquals(true, CertScanState.update(null, true))
        assertEquals(false, CertScanState.update(null, false))
    }
    @Test fun aReadableScanWins() {
        assertEquals(true, CertScanState.update(true, false))
        assertEquals(false, CertScanState.update(false, true))
    }
    @Test fun nothingKnownAnywhereStaysUnknown() = assertNull(CertScanState.update(null, null))
    @Test fun theOtherPageSAnswerFillsAPageThatKnowsNothing() {
        CertScanState.update(false, null)                       /* Home read "not installed" */
        assertEquals("Status, unreadable on its first scan, agrees with Home", false, CertScanState.update(null, null))
        assertEquals(true, CertScanState.update(true, null))
        assertEquals(true, CertScanState.update(null, null))
    }
    @Test fun aRemovedCaThenAnUnreadableScanIsStillMissingOnBothPages() {
        var home: Boolean? = CertScanState.update(true, null)
        var status: Boolean? = CertScanState.update(true, null)
        home = CertScanState.update(false, home)                /* removed, Home scans */
        status = CertScanState.update(null, status)             /* Status re-scan is unreadable */
        assertEquals(false, home); assertEquals(home, status)
    }
    @Test fun bothScreensGoThroughTheOneFunction() {
        val s = listOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt", "app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt").map { File(it) }.first { it.exists() }.readText()
        assertEquals("Home and Status each call it", 2, Regex("CertScanState\\.update\\(").findAll(s).count())
        assertFalse("Status no longer assigns the raw scan", s.contains("{ certInstalled = i; caDays = d;"))
        assertFalse("Home no longer assigns the raw scan", s.contains("if (inst != null) certInstalled = inst"))
    }
}
