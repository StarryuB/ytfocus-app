package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** lane/ca-isSetupDone-main. isSetupDone falls back to isCaInstalled (CA file load, first-run RSA keygen, scan of every system CA) when the wizard flag is not set
 *  but the filter ran before: an install whose CA was replaced (wizard reopened) or never finished pays that on EVERY cold start, and MainActivity called it
 *  up to three times on Main (onCreate, takeStartExtra with a non-null extra, onNewIntent). The cheap answer is read first; only a null answer runs the scan on IO,
 *  and the first frame waits for it (nothing drawn, no wrong screen). Source-text test like SetupDoneColdStartTest. NOT RUN. */
class SetupDoneOffMainTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").map(::File).first { it.exists() }.readText().filterNot { it.isWhitespace() }

    @Test fun cheapAnswerExistsAndKeepsTheRules() {
        val s = src("ui/SetupScreen.kt")
        assertTrue(s.contains("funsetupDoneFast(ctx:Context):Boolean?"))
        val body = s.substring(s.indexOf("funsetupDoneFast("), s.indexOf("funisSetupDone("))
        assertFalse("the fast answer must not scan the CA", body.contains("isCaInstalled"))
        assertTrue(body.contains("SetupFlow.hasRun(ctx)"))
    }

    @Test fun mainActivityNeverRunsTheScanOnMain() {
        val m = src("MainActivity.kt")
        assertFalse("onCreate scan on Main", m.contains("valsetupDone=isSetupDone(this)"))
        assertFalse("direct call on Main", Regex("""[^{]isSetupDone\(this\)""").containsMatchIn(m.replace("withContext(Dispatchers.IO){isSetupDone(this@MainActivity)}", "")))
        assertTrue(m.contains("setupDoneFast(this)"))
        assertTrue(m.contains("withContext(Dispatchers.IO){isSetupDone(this@MainActivity)}"))
    }

    @Test fun firstFrameWaitsForTheAnswerInsteadOfGuessing() {
        val m = src("MainActivity.kt")
        assertTrue(m.contains("?:return@YTFocusTheme"))
    }

    @Test fun startExtraAndNotificationTapStillDecideWithTheRealAnswer() {
        val m = src("MainActivity.kt")
        assertTrue(m.contains("NotifTargets.launchAction(a,"))
        assertTrue(m.contains("NotifTargets.screenFor(extra,"))
    }
}
