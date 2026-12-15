package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source pins for three holes in the Setup, Certificate and Topics screens (docs/SCREEN_EFFECTS_MODEL.md):
 * 1. Setup collects isRunning and lastError with initial = false / null although the StateFlow value is known at once.
 * 2. The Certificate page reads the installed state and the days left once: nothing re-reads on resume or when the installer returns.
 * 3. The Topics page starts from an empty list, so the first frame has no topics and every preset shows "+".
 * NOT COMPILED, NOT RUN (gradle is paused). It fails on purpose until the screens are fixed.
 */
class ScreenEffectsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ui(f: String) = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/$f")

    @Test fun setupStartsFromTheRealRunningState() {
        val s = ui("SetupScreen.kt")
        assertTrue(!s.contains("isRunning.collectAsState(initial=false)") && !s.contains("lastError.collectAsState(initial=null)"))
        assertTrue(s.contains("valrunningbyYtVpnService.isRunning.collectAsState()"))
        assertTrue(s.contains("valserviceErrorbyYtVpnService.lastError.collectAsState()"))
    }

    @Test fun certificatePageReadsAgainOnResumeAndAfterTheInstaller() {
        val s = ui("CertScreen.kt")
        assertTrue(s.contains("DisposableEffect(owner)") && s.contains("Lifecycle.Event.ON_RESUME)tick++"))
        /* the installer is opened with startActivity (no result): ON_RESUME is what re-reads when the user comes back */
        assertTrue(!s.contains("rememberLauncherForActivityResult"))
        assertTrue(s.contains("produceState<Boolean?>(installedOverride,tick)"))
        assertTrue(s.contains("produceState<Int?>(daysOverride,tick)"))
    }

    @Test fun topicsPageHoldsTheFrameUntilTheFirstRead() {
        val s = com.ytfocus.app.SrcPin.between(ui("TopicsUi.kt"), "funTopicsPage(", "funTopicEditPage(")
        assertTrue(s.contains("collectAsState(initial=nullasList<Topic>?)"))
        assertTrue(!s.contains("collectAsState(initial=emptyList())"))
        assertTrue(s.contains("topicsState==null)return@PageScaffold"))
    }
}
